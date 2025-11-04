package com.example.miniapp_reminderapp // PASTIKAN INI NAMA PAKET ANDA

import android.Manifest
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
// Impor binding yang benar
import com.example.miniapp_reminderapp.databinding.ActivityMainBinding
import com.example.miniapp_reminderapp.databinding.DialogEditReminderBinding // BARU
import com.example.miniapp_reminderapp.databinding.DialogReminderOptionsBinding // BARU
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

    // BARU: Kalender terpisah untuk dialog edit
    private var editDialogCalendar: Calendar = Calendar.getInstance()

    // ... (requestPermissionLauncher tidak berubah) ...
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

        askNotificationPermission()
        createNotificationChannel()

        setupRecyclerView()
        setupClickListeners()
    }

    private fun setupRecyclerView() {
        // MODIFIKASI: Berikan lambda click listener ke adapter
        reminderAdapter = ReminderAdapter(reminderList) { reminder, position ->
            // Panggil dialog opsi saat item diklik
            showOptionsDialog(reminder, position)
        }
        binding.rvReminders.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = reminderAdapter
        }

        // BARU: Tambahkan ItemTouchHelper untuk Swipe-to-Delete
        val itemTouchHelperCallback = object : ItemTouchHelper.SimpleCallback(
            0, // dragDirs (0 = tidak aktif)
            ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT // swipeDirs
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                return false // Tidak perlu drag-and-drop
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.adapterPosition
                val reminder = reminderList[position]

                // Panggil fungsi delete
                deleteReminder(reminder, position)
                Toast.makeText(this@MainActivity, "Reminder dihapus", Toast.LENGTH_SHORT).show()
            }
        }

        ItemTouchHelper(itemTouchHelperCallback).attachToRecyclerView(binding.rvReminders)
    }

    private fun setupClickListeners() {
        binding.btnSetTime.setOnClickListener {
            // Gunakan 'selectedCalendar' untuk input utama
            showDateTimePicker(selectedCalendar) {
                updateSelectedTimeText(binding.tvSelectedTime, selectedCalendar)
            }
        }

        binding.btnAddReminder.setOnClickListener {
            // MODIFIKASI: Logika ini sekarang HANYA untuk menambah
            addReminder()
        }
    }

    // MODIFIKASI: Buat fungsi ini lebih generik
    private fun showDateTimePicker(calendar: Calendar, onTimeSet: () -> Unit) {
        val currentDate = Calendar.getInstance()
        DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                calendar.set(Calendar.YEAR, year)
                calendar.set(Calendar.MONTH, month)
                calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)

                TimePickerDialog(
                    this,
                    { _, hourOfDay, minute ->
                        calendar.set(Calendar.HOUR_OF_DAY, hourOfDay)
                        calendar.set(Calendar.MINUTE, minute)
                        calendar.set(Calendar.SECOND, 0)

                        // Panggil callback setelah waktu diset
                        onTimeSet()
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

    // MODIFIKASI: Buat fungsi ini lebih generik
    private fun updateSelectedTimeText(textView: TextView, calendar: Calendar, prefix: String = "Waktu: ") {
        val sdf = SimpleDateFormat("HH:mm dd-MM-yyyy", Locale.getDefault())
        textView.text = "$prefix${sdf.format(calendar.time)}"
    }

    // BARU: Fungsi untuk dialog "Detail"
    private fun showOptionsDialog(reminder: Reminder, position: Int) {
        // Inflate layout kustom
        val dialogBinding = DialogReminderOptionsBinding.inflate(layoutInflater)
        val dialogView = dialogBinding.root

        // Buat dialog
        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(true) // Bisa dibatalkan
            .create()

        // Set data ke layout
        dialogBinding.tvDialogMessage.text = reminder.message
        dialogBinding.tvDialogTime.text = "Jadwal: ${reminder.getFormattedTime()}"

        // Set listener untuk tombol Edit
        dialogBinding.btnDialogEdit.setOnClickListener {
            dialog.dismiss() // Tutup dialog ini
            showEditDialog(reminder, position) // Buka dialog edit
        }

        // Set listener untuk tombol Delete
        dialogBinding.btnDialogDelete.setOnClickListener {
            dialog.dismiss() // Tutup dialog ini
            deleteReminder(reminder, position) // Hapus
        }

        dialog.show()
    }

    // BARU: Fungsi untuk dialog "Edit"
    private fun showEditDialog(reminder: Reminder, position: Int) {
        // Inflate layout kustom
        val dialogBinding = DialogEditReminderBinding.inflate(layoutInflater)
        val dialogView = dialogBinding.root

        // Set data awal ke dialog
        dialogBinding.etEditMessage.setText(reminder.message)
        // Salin waktu reminder ke kalender edit
        editDialogCalendar.timeInMillis = reminder.timeInMillis
        // Tampilkan waktu awal
        updateSelectedTimeText(dialogBinding.tvSelectedEditTime, editDialogCalendar)

        // Set listener untuk tombol "Ubah Waktu" di dalam dialog
        dialogBinding.btnEditSetTime.setOnClickListener {
            showDateTimePicker(editDialogCalendar) {
                // Update TextView di dalam dialog
                updateSelectedTimeText(dialogBinding.tvSelectedEditTime, editDialogCalendar)
            }
        }

        // Buat dialog
        AlertDialog.Builder(this)
            .setTitle("Edit Reminder")
            .setView(dialogView)
            .setPositiveButton("Update") { _, _ ->
                // Logika saat menekan "Update"
                val newMessage = dialogBinding.etEditMessage.text.toString()
                val newScheduledTime = editDialogCalendar.timeInMillis

                updateReminder(reminder, position, newMessage, newScheduledTime)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // BARU: Logika untuk update (dipisah dari add)
    private fun updateReminder(
        oldReminder: Reminder,
        position: Int,
        newMessage: String,
        newScheduledTime: Long
    ) {
        if (newMessage.isBlank()) {
            Toast.makeText(this, "Pesan tidak boleh kosong", Toast.LENGTH_SHORT).show()
            return
        }

        val currentTime = System.currentTimeMillis()
        if (newScheduledTime <= currentTime) {
            Toast.makeText(this, "Waktu yang dipilih harus di masa depan", Toast.LENGTH_SHORT).show()
            return
        }

        val delay = newScheduledTime - currentTime

        // 1. Batalkan worker yang lama
        WorkManager.getInstance(this).cancelWorkById(UUID.fromString(oldReminder.id))

        // 2. Jadwalkan worker yang baru
        val newWorkId = scheduleReminderWorker(delay, newMessage)

        // 3. Update item di dalam list
        val updatedReminder = Reminder(newWorkId.toString(), newMessage, newScheduledTime)
        reminderList[position] = updatedReminder
        reminderAdapter.notifyItemChanged(position)

        Toast.makeText(this, "Reminder berhasil di-update!", Toast.LENGTH_SHORT).show()
    }


    // FUNGSI INI TETAP ADA, untuk menghapus
    private fun deleteReminder(reminder: Reminder, position: Int) {
        // 1. Batalkan WorkManager
        WorkManager.getInstance(this).cancelWorkById(UUID.fromString(reminder.id))

        // 2. Hapus dari list
        if (position >= 0 && position < reminderList.size) {
            reminderList.removeAt(position)
            // 3. Beri tahu adapter
            reminderAdapter.notifyItemRemoved(position)
            // Pastikan posisi lain di-update jika perlu
            reminderAdapter.notifyItemRangeChanged(position, reminderList.size)
        } else {
            // Jika posisi tidak valid (jarang terjadi tapi aman), refresh semua
            val index = reminderList.indexOf(reminder)
            if (index != -1) {
                reminderList.removeAt(index)
                reminderAdapter.notifyItemRemoved(index)
                reminderAdapter.notifyItemRangeChanged(index, reminderList.size)
            } else {
                reminderAdapter.notifyDataSetChanged()
            }
        }
    }

    // MODIFIKASI: Ini sekarang HANYA untuk menambah baru
    private fun addReminder() {
        val message = binding.etMessage.text.toString()
        if (message.isBlank()) {
            Toast.makeText(this, "Pesan tidak boleh kosong", Toast.LENGTH_SHORT).show()
            return
        }

        val currentTime = System.currentTimeMillis()
        val scheduledTime = selectedCalendar.timeInMillis

        if (scheduledTime <= currentTime || binding.tvSelectedTime.text.isBlank()) {
            Toast.makeText(this, "Waktu yang dipilih harus di masa depan", Toast.LENGTH_SHORT).show()
            return
        }

        // Hitung delay
        val delay = scheduledTime - currentTime

        // Jadwalkan Worker
        val workId = scheduleReminderWorker(delay, message)

        // Tambahkan ke list UI
        val newReminder = Reminder(workId.toString(), message, scheduledTime)
        reminderList.add(newReminder)
        reminderAdapter.notifyItemInserted(reminderList.size - 1)

        Toast.makeText(this, "Pengingat berhasil dibuat!", Toast.LENGTH_SHORT).show()

        // Reset input
        resetInputFields()
    }

    // MODIFIKASI: Disederhanakan
    private fun resetInputFields() {
        binding.etMessage.text?.clear()
        binding.tvSelectedTime.text = ""
        selectedCalendar = Calendar.getInstance() // Reset kalender utama
    }

    // MODIFIKASI: Ubah fungsi ini agar me-return UUID (Tidak berubah dari sebelumnya)
    private fun scheduleReminderWorker(delay: Long, message: String): UUID {
        // Buat ID unik untuk worker
        val workId = UUID.randomUUID()

        // Buat Input Data untuk Worker
        val workData = Data.Builder()
            .putString(ReminderWorker.KEY_MESSAGE, message)
            .build()

        // Buat Work Request
        val workRequest = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workData)
            .setId(workId) // Set ID di sini
            .build()

        // Kirim Work Request ke WorkManager
        WorkManager.getInstance(this).enqueue(workRequest)

        // Kembalikan ID agar bisa disimpan di object Reminder
        return workId
    }


    // --- Manajemen Izin dan Channel Notifikasi (Tidak Berubah) ---

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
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
            // MODIFIKASI DI BARIS INI:
            val notificationManager: NotificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager // <-- Diubah ke NOTIFICATION_SERVICE
            notificationManager.createNotificationChannel(channel)
        }
    }
}