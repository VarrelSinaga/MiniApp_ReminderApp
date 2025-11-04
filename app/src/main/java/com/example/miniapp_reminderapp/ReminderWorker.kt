package com.example.miniapp_reminderapp

import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class ReminderWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    companion object {
        const val KEY_MESSAGE = "reminder_message"
    }

    override suspend fun doWork(): Result {
        // Ambil pesan dari input data
        val message = inputData.getString(KEY_MESSAGE) ?: return Result.failure()

        // Buat intent untuk memulai service
        val serviceIntent = Intent(context, ReminderService::class.java).apply {
            putExtra(ReminderService.EXTRA_MESSAGE, message)
        }

        // Mulai foreground service
        try {
            context.startForegroundService(serviceIntent)
            return Result.success()
        } catch (e: Exception) {
            // Tangani error jika service gagal dimulai
            return Result.failure()
        }
    }
}