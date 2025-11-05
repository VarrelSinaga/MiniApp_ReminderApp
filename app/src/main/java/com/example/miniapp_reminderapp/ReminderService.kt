package com.example.miniapp_reminderapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

class ReminderService : Service() {

    companion object {
        const val CHANNEL_ID = "ReminderChannel"
        const val NOTIFICATION_ID = 1
        const val EXTRA_MESSAGE = "extra_message"
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val message = intent?.getStringExtra(EXTRA_MESSAGE) ?: "Waktunya Pengingat!"

        // Buat Channel (Hanya perlu sekali, tapi aman dipanggil di sini)
        createNotificationChannel()

        // Intent untuk membuka aplikasi saat notifikasi diklik
        val pendingIntent: PendingIntent =
            Intent(this, MainActivity::class.java).let { notificationIntent ->
                PendingIntent.getActivity(
                    this, 0, notificationIntent,
                    PendingIntent.FLAG_IMMUTABLE
                )
            }

        // Buat notifikasi
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Reminder App")
            .setContentText(message)
            .setSmallIcon(R.drawable.ic_launcher_foreground) // Ganti dengan ikon Anda
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .build()

        // Jalankan sebagai foreground service
        startForeground(NOTIFICATION_ID, notification)

        // Kita bisa menghentikan service setelah notifikasi muncul,
        // tapi untuk pengingat, biarkan notifikasi tetap ada.
        // Jika Anda ingin service berhenti, panggil stopSelf()
        // stopSelf()

        return START_NOT_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Channel Pengingat"
            val descriptionText = "Channel untuk notifikasi pengingat"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager: NotificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null // Tidak perlu binding
    }
}