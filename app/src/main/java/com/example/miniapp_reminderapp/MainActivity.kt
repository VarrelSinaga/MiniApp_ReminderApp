package com.example.miniapp_reminderapp

import android.Manifest
import android.app.DatePickerDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.miniapp_reminderapp.databinding.ActivityMainBinding
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val reminderList = mutableListOf<Reminder>()
    private lateinit var reminderAdapter: ReminderAdapter

    private var selectedCalendar: Calendar = Calendar.getInstance()

    // Launcher untuk meminta izin notifikasi
    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean ->
            if (isGranted) {
                Toast.makeText(this, "Izin notifikasi diberikan", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Izin notifikasi ditolak", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Minta izin saat aplikasi dibuka (jika perlu)
        askNotificationPermission()
        // Buat channel notifikasi (meskipun sudah ada di service, baik untuk dibuat di awal)
        createNotificationChannel()

        setupRecyclerView()
        setupClickListeners()
    }

    private fun setupRecyclerView() {
        reminderAdapter = ReminderAdapter(reminderList)
        binding.rvReminders.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = reminderAdapter
        }
    }

    private fun setupClickListeners() {
        binding.btnSetTime.setOnClickListener {
            showDateTimePicker()
        }

        binding.btnAddReminder.setOnClickListener {
            val message = binding.etMessage.text.toString()
            addReminder(message)
        }
    }

    private fun showDateTimePicker() {
        val currentDate = Calendar.getInstance()
        DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                selectedCalendar.set(Calendar.YEAR, year)
                selectedCalendar.set(Calendar.MONTH, month)
                selectedCalendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)

                TimePickerDialog(
                    this,
                    { _, hourOfDay, minute ->
                        selectedCalendar.set(Calendar.HOUR_OF_DAY, hourOfDay)
                        selectedCalendar.set(Calendar.MINUTE, minute)
                        selectedCalendar.set(Calendar.SECOND, 0)
                        updateSelectedTimeText()
                    },
                    currentDate.get(Calendar.HOUR_OF_DAY),
                    currentDate.get(Calendar.MINUTE),
                    true
                ).show()
            },
            currentDate.get(Calendar.YEAR),
            currentDate.get(Calendar.MONTH),
            currentDate.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun updateSelectedTimeText() {
        val sdf = SimpleDateFormat("HH:mm dd-MM-yyyy", Locale.getDefault())
        binding.tvSelectedTime.text = "Waktu: ${sdf.format(selectedCalendar.time)}"
    }

    private fun addReminder(message: String) {
        if (message.isBlank()) {
            Toast.makeText(this, "Pesan tidak boleh kosong", Toast.LENGTH_SHORT).show()
            return
        }

        val currentTime = System.currentTimeMillis()
        val scheduledTime = selectedCalendar.timeInMillis

        if (scheduledTime <= currentTime) {
            Toast.makeText(this, "Waktu yang dipilih harus di masa depan", Toast.LENGTH_SHORT).show()
            return
        }

        // Hitung delay
        val delay = scheduledTime - currentTime

        // Buat ID unik untuk worker
        val workId = UUID.randomUUID()

        // Jadwalkan Worker
        scheduleReminderWorker(delay, message, workId)

        // Tambahkan ke list UI
        val newReminder = Reminder(workId.toString(), message, scheduledTime)
        reminderList.add(newReminder)
        reminderAdapter.notifyItemInserted(reminderList.size - 1)

        // Reset input
        binding.etMessage.text?.clear()
        binding.tvSelectedTime.text = ""
        selectedCalendar = Calendar.getInstance()
    }

    private fun scheduleReminderWorker(delay: Long, message: String, workId: UUID) {
        // Buat Input Data untuk Worker
        val workData = Data.Builder()
            .putString(ReminderWorker.KEY_MESSAGE, message)
            .build()

        // Buat Work Request
        val workRequest = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workData)
            .setId(workId)
            .build()

        // Kirim Work Request ke WorkManager
        WorkManager.getInstance(this).enqueue(workRequest)

        Toast.makeText(this, "Pengingat berhasil dibuat!", Toast.LENGTH_SHORT).show()
    }

    // --- Manajemen Izin dan Channel Notifikasi ---

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                // Minta izin
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Channel Pengingat"
            val descriptionText = "Channel untuk notifikasi pengingat"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(ReminderService.CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager: NotificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
}