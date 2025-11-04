package com.example.miniapp_reminderapp

import java.text.SimpleDateFormat
import java.util.Locale

data class Reminder(
    val id: String, // Kita akan gunakan ID dari WorkManager
    val message: String,
    val timeInMillis: Long
) {
    fun getFormattedTime(): String {
        val sdf = SimpleDateFormat("HH:mm dd-MM-yyyy", Locale.getDefault())
        return sdf.format(timeInMillis)
    }
}