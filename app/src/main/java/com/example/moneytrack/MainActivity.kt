package com.example.moneytrack

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.os.Build
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.*
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val PRIMARY = 0xFF0F766E.toInt()
private const val BG = 0xFFF3F6F5.toInt()
private const val INK = 0xFF17302D.toInt()
private const val MUTED = 0xFF6B7C79.toInt()
private const val GREEN = 0xFF15803D.toInt()
private const val RED = 0xFFC2410C.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()

class MainActivity : Activity() {
    private lateinit var db: DatabaseHelper
    private lateinit var content: LinearLayout
    private lateinit var list: LinearLayout
    private val locale = Locale("in", "ID")
    private val rupiah = NumberFormat.getCurrencyInstance(locale).apply { maximumFractionDigits = 0 }
    private val dateFormat = SimpleDateFormat("dd-MM-yyyy", locale)
    private val month = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }
    private var tab = 0 // 0 transaksi, 1 statistik, 2 profil
    private val prefs by lazy { getPreferences(MODE_PRIVATE) }
    private var query = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = DatabaseHelper(this)
        render()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(color: Int, radius: Int = 18) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun label(value: String, size: Int, color: Int = INK, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
        }

    private fun column(color: Int? = null, pad: Int = 0) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        if (color != null) background = shape(color)
        setPadding(dp(pad), dp(pad), dp(pad), dp(pad))
    }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        views.forEachIndexed { i, v ->
            addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) leftMargin = dp(8) })
        }
    }

    private fun LinearLayout.add(view: View, top: Int = 12) =
        addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })

    private fun button(value: String, fill: Int, textColor: Int, action: () -> Unit) =
        label(value, 15, textColor, true).apply {
            gravity = Gravity.CENTER
            background = shape(fill, 14)
            setPadding(dp(12), dp(13), dp(12), dp(13))
            setOnClickListener { action() }
        }

    private fun monthData(): List<Transaction> {
        val suffix = SimpleDateFormat("-MM-yyyy", locale).format(month.time)
        return db.getTransactions().filter { it.date.endsWith(suffix) }
            .sortedByDescending { it.date.take(2) }
    }

    private fun total(data: List<Transaction>, type: String) =
        data.filter { it.type == type }.sumOf { it.amount }

    private fun render() {
        val data = monthData()
        val all = db.getTransactions()
        val expense = total(data, "Keluar")
        val page = column(pad = 20)

        page.add(label("MoneyTrack", 26, PRIMARY, true), 0)
        page.add(row(*listOf("Transaksi", "Statistik", "Profil").mapIndexed { i, name ->
            button(name, if (tab == i) PRIMARY else WHITE, if (tab == i) WHITE else MUTED) { tab = i; render() }
        }.toTypedArray()))
        if (tab == 2) {
            renderProfile(page, all)
            show(page)
            return
        }
        page.add(row(
            button("‹", WHITE, PRIMARY) { month.add(Calendar.MONTH, -1); render() },
            label(SimpleDateFormat("MMMM yyyy", locale).format(month.time), 16, bold = true)
                .apply { gravity = Gravity.CENTER; minWidth = dp(150) },
            button("›", WHITE, PRIMARY) { month.add(Calendar.MONTH, 1); render() }
        ))

        val hero = column(PRIMARY, 20)
        hero.add(label("Total saldo", 13, 0xFFCCEBE6.toInt()), 0)
        hero.add(label(rupiah.format(total(all, "Masuk") - total(all, "Keluar")), 32, WHITE, true), 2)
        hero.add(row(
            label("Pemasukan\n" + rupiah.format(total(data, "Masuk")), 14, WHITE),
            label("Pengeluaran\n" + rupiah.format(expense), 14, WHITE)
        ), 16)
        page.add(hero)

        val budget = prefs.getLong("budget", 0)
        val card = column(WHITE, 16)
        card.add(label("Limit pengeluaran bulanan", 15, bold = true), 0)
        if (budget > 0) {
            card.add(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = (expense * 100 / budget).coerceAtMost(100).toInt()
            }, 6)
            val left = budget - expense
            card.add(label(
                if (left >= 0) "Sisa ${rupiah.format(left)} dari limit ${rupiah.format(budget)}"
                else "Melebihi limit ${rupiah.format(-left)}",
                13, if (left >= 0) MUTED else RED
            ), 4)
        } else card.add(label("Ketuk untuk mengatur batas pengeluaran", 13, MUTED), 4)
        card.setOnClickListener { showLimitDialog("budget", "Limit bulanan") }
        page.add(card)

        content = column()
        page.add(content, 0)
        if (tab == 1) renderStats(data) else {
            content.add(EditText(this).apply {
                hint = "Cari nama atau kategori"
                setText(query)
                setSingleLine()
                textSize = 14f
                background = shape(WHITE, 14)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: Editable?) { query = s.toString(); renderList(data) }
                })
            })
            list = column()
            content.add(list, 0)
            renderList(data)
        }

        show(page)
    }

    private fun show(page: View) {
        val root = column()
        root.setBackgroundColor(BG)
        root.fitsSystemWindows = true
        root.addView(ScrollView(this).apply { addView(page) }, LinearLayout.LayoutParams(-1, 0, 1f))
        if (tab != 2) root.addView(button("+ Tambah transaksi", PRIMARY, WHITE) { showForm(null) },
            LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(20), dp(8), dp(20), dp(12)) })
        setContentView(root)
    }

    private fun renderList(data: List<Transaction>) {
        list.removeAllViews()
        val shown = data.filter { it.title.contains(query, true) || it.category.contains(query, true) }
        if (shown.isEmpty()) list.add(label(
            if (query.isEmpty()) "Belum ada transaksi bulan ini. Tekan tombol tambah untuk mulai."
            else "Tidak ada transaksi yang cocok.", 14, MUTED), 20)
        shown.forEach { item ->
            val income = item.type == "Masuk"
            val card = column(WHITE, 14)
            card.add(row(
                label(item.title, 16, bold = true),
                label((if (income) "+ " else "- ") + rupiah.format(item.amount), 15, if (income) GREEN else RED, true)
                    .apply { gravity = Gravity.END }
            ), 0)
            card.add(label("${item.category}, ${item.date}", 12, MUTED), 4)
            card.setOnClickListener { showForm(item) }
            list.add(card, 10)
        }
    }

    private fun renderStats(data: List<Transaction>) {
        val expenses = data.filter { it.type == "Keluar" }
        val sum = expenses.sumOf { it.amount }
        val card = column(WHITE, 16)
        card.add(label("Pengeluaran per kategori", 15, bold = true), 0)
        if (sum == 0L) card.add(label("Belum ada pengeluaran bulan ini.", 13, MUTED))
        expenses.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }.forEach { (name, value) ->
                val percent = (value * 100 / sum).toInt()
                card.add(label("$name ($percent%)  ${rupiah.format(value)}", 13), 14)
                card.add(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100
                    progress = percent
                }, 2)
            }
        content.add(card)
        content.add(button("Bagikan laporan", WHITE, PRIMARY) { share(data) })
    }

    private fun share(data: List<Transaction>) {
        val report = buildString {
            appendLine("Laporan MoneyTrack, ${SimpleDateFormat("MMMM yyyy", locale).format(month.time)}")
            appendLine("Pemasukan: ${rupiah.format(total(data, "Masuk"))}")
            appendLine("Pengeluaran: ${rupiah.format(total(data, "Keluar"))}")
            data.forEach { appendLine("${it.date} | ${it.type} | ${it.title} | ${rupiah.format(it.amount)}") }
        }
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report)
        startActivity(Intent.createChooser(intent, "Bagikan laporan"))
    }

    private fun numberInput(hintText: String) = EditText(this).apply {
        hint = hintText
        inputType = InputType.TYPE_CLASS_NUMBER
        filters = arrayOf(InputFilter.LengthFilter(12))
    }

    private fun showLimitDialog(key: String, title: String) {
        val input = numberInput("Contoh: 100000 (0 = nonaktif)")
        val current = prefs.getLong(key, 0)
        if (current > 0) input.setText(current.toString())
        val panel = column(pad = 20).apply { add(input) }
        AlertDialog.Builder(this).setTitle(title).setView(panel)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Simpan") { _, _ ->
                prefs.edit().putLong(key, input.text.toString().toLongOrNull() ?: 0).apply()
                render()
                checkLimit()
            }.show()
    }

    // Peringatan jika pengeluaran hari ini atau bulan ini melewati limit
    private fun checkLimit() {
        val today = dateFormat.format(Date())
        val all = db.getTransactions()
        val warnings = listOf(
            Triple("harian", "daily", all.filter { it.date == today }),
            Triple("bulanan", "budget", all.filter { it.date.endsWith(today.drop(2)) })
        ).mapNotNull { (name, key, data) ->
            val limit = prefs.getLong(key, 0)
            val over = total(data, "Keluar") - limit
            if (limit > 0 && over > 0) "Limit $name terlampaui ${rupiah.format(over)}" else null
        }
        if (warnings.isEmpty()) return
        val message = warnings.joinToString("\n")
        notifyUser(message)
        AlertDialog.Builder(this).setTitle("Pengeluaran melebihi limit")
            .setMessage(message).setPositiveButton("Mengerti", null).show()
    }

    private fun notifyUser(message: String) {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel("limit", "Peringatan limit", NotificationManager.IMPORTANCE_HIGH))
            Notification.Builder(this, "limit")
        } else @Suppress("DEPRECATION") Notification.Builder(this).setPriority(Notification.PRIORITY_HIGH)
            .setDefaults(Notification.DEFAULT_ALL)
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        manager.notify(1, builder.setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("MoneyTrack: limit terlampaui")
            .setContentText(message.replace("\n", ". "))
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setContentIntent(open).setAutoCancel(true).build())
    }

    private fun renderProfile(page: LinearLayout, all: List<Transaction>) {
        val name = prefs.getString("name", "") ?: ""

        val head = column(PRIMARY, 20).apply { gravity = Gravity.CENTER_HORIZONTAL }
        val avatar = label(name.take(1).uppercase().ifEmpty { "?" }, 30, PRIMARY, true).apply {
            gravity = Gravity.CENTER
            background = shape(WHITE, 40)
        }
        head.addView(avatar, LinearLayout.LayoutParams(dp(80), dp(80)))
        head.add(label(name.ifEmpty { "Nama belum diisi" }, 20, WHITE, true).apply { gravity = Gravity.CENTER })
        page.add(head, 16)
        page.add(button("Ubah profil", WHITE, PRIMARY) { showProfileDialog() })

        val summary = column(WHITE, 16)
        summary.add(label("Ringkasan semua catatan", 15, bold = true), 0)
        summary.add(label("Jumlah transaksi: ${all.size}", 14), 8)
        summary.add(label("Total pemasukan: ${rupiah.format(total(all, "Masuk"))}", 14, GREEN), 6)
        summary.add(label("Total pengeluaran: ${rupiah.format(total(all, "Keluar"))}", 14, RED), 6)
        page.add(summary)

        listOf("daily" to "Limit harian", "budget" to "Limit bulanan").forEach { (key, title) ->
            val limit = prefs.getLong(key, 0)
            val value = if (limit > 0) rupiah.format(limit) else "Belum diatur"
            page.add(button("$title: $value", WHITE, INK) { showLimitDialog(key, title) })
        }
    }

    private fun showProfileDialog() {
        val name = EditText(this).apply { hint = "Nama"; setSingleLine(); setText(prefs.getString("name", "")) }
        val panel = column(pad = 20).apply { add(name) }
        AlertDialog.Builder(this).setTitle("Ubah profil").setView(panel)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Simpan") { _, _ ->
                prefs.edit().putString("name", name.text.toString().trim()).apply()
                render()
            }.show()
    }

    private fun spinner(items: List<String>) = Spinner(this).apply {
        adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, items)
    }

    // Satu form untuk tambah (item = null) dan ubah transaksi
    private fun showForm(item: Transaction?) {
        val title = EditText(this).apply { hint = "Contoh: First Date"; setText(item?.title ?: "") }
        val amount = numberInput("Nominal (contoh: 250000)").apply { setText(item?.amount?.toString() ?: "") }
        val types = listOf("Keluar", "Masuk")
        val type = spinner(listOf("Pengeluaran", "Pemasukan"))
        type.setSelection(if (item?.type == "Masuk") 1 else 0)
        val category = spinner(emptyList())
        type.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, position: Int, id: Long) {
                val names = if (position == 0)
                    listOf("Makanan", "Transportasi", "Belanja", "Tagihan", "Pendidikan", "Hiburan", "Lainnya")
                else listOf("Gaji", "Uang saku", "Bonus", "Usaha", "Lainnya")
                category.adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, names)
                category.setSelection(names.indexOf(item?.category).coerceAtLeast(0))
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }

        val day = Calendar.getInstance()
        if (item != null) dateFormat.parse(item.date)?.let { day.time = it }
        lateinit var dateButton: TextView
        dateButton = button("Tanggal: ${dateFormat.format(day.time)}", BG, INK) {
            DatePickerDialog(this, { _, y, m, d ->
                day.set(y, m, d)
                dateButton.text = "Tanggal: ${dateFormat.format(day.time)}"
            }, day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH)).show()
        }

        val panel = column(pad = 20)
        listOf(title, amount, type, category, dateButton).forEach { panel.add(it, 8) }

        val builder = AlertDialog.Builder(this)
            .setTitle(if (item == null) "Tambah transaksi" else "Ubah transaksi")
            .setView(ScrollView(this).apply { addView(panel) })
            .setNegativeButton("Batal", null)
            .setPositiveButton("Simpan", null)
        if (item != null) builder.setNeutralButton("Hapus") { _, _ -> confirmDelete(item) }
        val dialog = builder.show()
        // Dipasang setelah show() agar dialog tidak tertutup saat input salah
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val name = title.text.toString().trim()
            val value = amount.text.toString().toLongOrNull()
            if (name.isEmpty() || value == null || value <= 0) {
                Toast.makeText(this, "Isi nama dan nominal dengan benar", Toast.LENGTH_SHORT).show()
            } else {
                db.saveTransaction(item?.id, name, value, types[type.selectedItemPosition],
                    dateFormat.format(day.time), category.selectedItem.toString())
                month.time = day.time
                month.set(Calendar.DAY_OF_MONTH, 1)
                dialog.dismiss()
                render()
                if (types[type.selectedItemPosition] == "Keluar") checkLimit()
            }
        }
    }

    private fun confirmDelete(item: Transaction) {
        AlertDialog.Builder(this).setMessage("Hapus transaksi ${item.title}?")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Hapus") { _, _ -> db.deleteTransaction(item.id); render() }
            .show()
    }

    override fun onDestroy() {
        db.close()
        super.onDestroy()
    }
}