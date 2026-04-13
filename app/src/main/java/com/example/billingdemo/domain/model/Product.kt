package com.example.billingdemo.domain.model

data class Product(
    val id: String,
    val name: String,
    val description: String,
    val formattedPrice: String,
    val type: ProductType,
    val billingPeriod: String? = null,
    val isOwned: Boolean = false,
)
