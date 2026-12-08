package com.example.spott.drafts

data class ParkingReportDraft(
    val id: String,
    val location: String,
    val latitude: Double?,
    val longitude: Double?,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long
)
