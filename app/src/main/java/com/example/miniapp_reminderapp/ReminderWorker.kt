package com.example.miniapp_reminderapp // PASTIKAN INI NAMA PAKET ANDA

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Worker
import androidx.work.WorkerParameters

class ReminderWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : Worker(context, workerParams) {

    // Kunci ini HARUS SAMA dengan yang ada di MainActivity
    companion object {
        const val KEY_MESSAGE = "KEY_MESSAGE"
    }

    override fun doWork(): Result {
        try {
            // 1. Ambil data pesan dari input
            val message = inputData.getString(KEY_MESSAGE)

            if (message.isNullOrBlank()) {
                // Jika pesan tidak ada, anggap pekerjaan gagal
                return Result.failure()
            }

            // 2. Buat Notifikasi
            showNotification(message)

            // 3. Kembalikan status sukses
            return Result.success()

        } catch (e: Exception) {
            // Jika ada error, kembalikan status gagal
            return Result.failure()
        }
    }

    private fun showNotification(message: String) {
        // Buat Intent untuk membuka MainActivity saat notifikasi di-klik
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent: PendingIntent = PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE
        )

        // ID Channel HARUS SAMA dengan yang di MainActivity
        // Menggunakan ReminderService.CHANNEL_ID di MainActivity
        val channelId = ReminderService.CHANNEL_ID

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle("Reminder App")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH) // Penting untuk heads-up
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        // Tampilkan Notifikasi
        with(NotificationManagerCompat.from(context)) {
            // notificationId bisa acak, atau berdasarkan ID pengingat
            val notificationId = System.currentTimeMillis().toInt()
            notify(notificationId, builder.build())
        }
    }
}