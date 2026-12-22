package com.example.moneytrack

data class Transaction(
    val id: Int,
    val title: String,
    val amount: Long,
    val type: String,
    val date: String,
    val category: String
)
