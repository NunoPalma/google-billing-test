package com.example.billingdemo.domain.model

data class Product(
    val id: String,
    val name: String,
    val description: String,
    val formattedPrice: String,
    val isOwned: Boolean = false,
)
