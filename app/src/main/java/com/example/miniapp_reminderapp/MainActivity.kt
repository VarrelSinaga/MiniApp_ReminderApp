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
import android.view.View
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
import com.example.miniapp_reminderapp.databinding.DialogAddReminderBinding // BARU
import com.example.miniapp_reminderapp.databinding.DialogEditReminderBinding
import com.example.miniapp_reminderapp.databinding.DialogReminderOptionsBinding
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val reminderList = mutableListOf<Reminder>()
    private lateinit var reminderAdapter: ReminderAdapter

    // Kalender untuk dialog edit (tetap ada)
    private var editDialogCalendar: Calendar = Calendar.getInstance()

    // BARU: Kalender terpisah untuk dialog TAMBAH
    private var addDialogCalendar: Calendar = Calendar.getInstance()
    private var isAddTimeSet = false // Flag untuk cek apa waktu sudah diatur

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

        // BARU: Set Toolbar
        setSupportActionBar(binding.toolbar)
        supportActionBar?.title = "My Reminder"

        askNotificationPermission()
        createNotificationChannel()

        setupRecyclerView()
        setupClickListeners()

        // BARU: Cek status daftar kosong saat pertama dibuka
        checkListEmpty()
    }

    // BARU: Fungsi untuk cek daftar kosong dan tampilkan pesan
    private fun checkListEmpty() {
        if (reminderList.isEmpty()) {
            binding.rvReminders.visibility = View.GONE
            binding.tvEmptyView.visibility = View.VISIBLE
        } else {
            binding.rvReminders.visibility = View.VISIBLE
            binding.tvEmptyView.visibility = View.GONE
        }
    }

    private fun setupRecyclerView() {
        reminderAdapter = ReminderAdapter(reminderList) { reminder, position ->
            showOptionsDialog(reminder, position)
        }
        binding.rvReminders.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = reminderAdapter
        }

        // ... (ItemTouchHelper untuk swipe-to-delete tidak berubah) ...
        val itemTouchHelperCallback = object : ItemTouchHelper.SimpleCallback(
            0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.adapterPosition
                val reminder = reminderList[position]

                deleteReminder(reminder, position)
                Toast.makeText(this@MainActivity, "Reminder dihapus", Toast.LENGTH_SHORT).show()
            }
        }
        ItemTouchHelper(itemTouchHelperCallback).attachToRecyclerView(binding.rvReminders)
    }

    // MODIFIKASI: Listener sekarang hanya untuk FAB
    private fun setupClickListeners() {
        binding.fabAddReminder.setOnClickListener {
            showAddDialog()
        }
    }

    // BARU: Fungsi untuk dialog "Tambah"
    private fun showAddDialog() {
        // Inflate layout kustom
        val dialogBinding = DialogAddReminderBinding.inflate(layoutInflater)
        val dialogView = dialogBinding.root

        // Reset kalender tambah & flag
        addDialogCalendar = Calendar.getInstance()
        isAddTimeSet = false

        // Set listener untuk tombol "Atur Waktu" di dalam dialog
        dialogBinding.btnAddSetTime.setOnClickListener {
            showDateTimePicker(addDialogCalendar) {
                // Update TextView di dalam dialog tambah
                updateSelectedTimeText(dialogBinding.tvSelectedAddTime, addDialogCalendar)
                isAddTimeSet = true // Tandai bahwa waktu sudah diatur
            }
        }

        // Buat dialog
        AlertDialog.Builder(this)
            .setTitle("Buat Reminder Baru")
            .setView(dialogView)
            .setPositiveButton("Tambah", null) // Set null dulu agar bisa divalidasi
            .setNegativeButton("Batal", null)
            .create()
            .apply {
                // Ambil tombol positif dan override listener-nya untuk validasi
                setOnShowListener {
                    getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val message = dialogBinding.etAddMessage.text.toString()
                        val scheduledTime = addDialogCalendar.timeInMillis

                        // Validasi
                        if (message.isBlank()) {
                            Toast.makeText(this@MainActivity, "Pesan tidak boleh kosong", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        if (!isAddTimeSet) {
                            Toast.makeText(this@MainActivity, "Waktu harus diatur", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        if (scheduledTime <= System.currentTimeMillis()) {
                            Toast.makeText(this@MainActivity, "Waktu yang dipilih harus di masa depan", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }

                        // Jika lolos validasi, panggil fungsi add
                        createNewReminder(message, scheduledTime)
                        dismiss() // Tutup dialog
                    }
                }
                show()
            }
    }

    // BARU: Logika inti untuk menambah (dipisah dari UI)
    private fun createNewReminder(message: String, scheduledTime: Long) {
        val currentTime = System.currentTimeMillis()
        val delay = scheduledTime - currentTime

        // Jadwalkan Worker
        val workId = scheduleReminderWorker(delay, message)

        // Tambahkan ke list UI
        val newReminder = Reminder(workId.toString(), message, scheduledTime)
        reminderList.add(newReminder)
        reminderAdapter.notifyItemInserted(reminderList.size - 1)

        // Cek status daftar (agar pesan "kosong" hilang)
        checkListEmpty()

        Toast.makeText(this, "Pengingat berhasil dibuat!", Toast.LENGTH_SHORT).show()
    }


    // ... (Fungsi showDateTimePicker dan updateSelectedTimeText tidak berubah) ...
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

    private fun updateSelectedTimeText(textView: TextView, calendar: Calendar, prefix: String = "Waktu: ") {
        val sdf = SimpleDateFormat("HH:mm dd-MM-yyyy", Locale.getDefault())
        textView.text = "$prefix${sdf.format(calendar.time)}"
    }

    // ... (Fungsi showOptionsDialog dan showEditDialog tidak berubah) ...
    private fun showOptionsDialog(reminder: Reminder, position: Int) {
        val dialogBinding = DialogReminderOptionsBinding.inflate(layoutInflater)
        val dialogView = dialogBinding.root
        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(true)
            .create()

        dialogBinding.tvDialogMessage.text = reminder.message
        dialogBinding.tvDialogTime.text = "Jadwal: ${reminder.getFormattedTime()}"

        dialogBinding.btnDialogEdit.setOnClickListener {
            dialog.dismiss()
            showEditDialog(reminder, position)
        }

        dialogBinding.btnDialogDelete.setOnClickListener {
            dialog.dismiss()
            deleteReminder(reminder, position)
        }

        dialog.show()
    }

    private fun showEditDialog(reminder: Reminder, position: Int) {
        val dialogBinding = DialogEditReminderBinding.inflate(layoutInflater)
        val dialogView = dialogBinding.root

        dialogBinding.etEditMessage.setText(reminder.message)
        editDialogCalendar.timeInMillis = reminder.timeInMillis
        updateSelectedTimeText(dialogBinding.tvSelectedEditTime, editDialogCalendar)

        dialogBinding.btnEditSetTime.setOnClickListener {
            showDateTimePicker(editDialogCalendar) {
                updateSelectedTimeText(dialogBinding.tvSelectedEditTime, editDialogCalendar)
            }
        }

        AlertDialog.Builder(this)
            .setTitle("Edit Reminder")
            .setView(dialogView)
            .setPositiveButton("Update") { _, _ ->
                val newMessage = dialogBinding.etEditMessage.text.toString()
                val newScheduledTime = editDialogCalendar.timeInMillis

                updateReminder(reminder, position, newMessage, newScheduledTime)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ... (Fungsi updateReminder tidak berubah) ...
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
        WorkManager.getInstance(this).cancelWorkById(UUID.fromString(oldReminder.id))
        val newWorkId = scheduleReminderWorker(delay, newMessage)
        val updatedReminder = Reminder(newWorkId.toString(), newMessage, newScheduledTime)
        reminderList[position] = updatedReminder
        reminderAdapter.notifyItemChanged(position)

        Toast.makeText(this, "Reminder berhasil di-update!", Toast.LENGTH_SHORT).show()
    }


    // MODIFIKASI: Panggil checkListEmpty() setelah menghapus
    private fun deleteReminder(reminder: Reminder, position: Int) {
        WorkManager.getInstance(this).cancelWorkById(UUID.fromString(reminder.id))

        if (position >= 0 && position < reminderList.size) {
            reminderList.removeAt(position)
            reminderAdapter.notifyItemRemoved(position)
            reminderAdapter.notifyItemRangeChanged(position, reminderList.size)
        } else {
            val index = reminderList.indexOf(reminder)
            if (index != -1) {
                reminderList.removeAt(index)
                reminderAdapter.notifyItemRemoved(index)
                reminderAdapter.notifyItemRangeChanged(index, reminderList.size)
            } else {
                reminderAdapter.notifyDataSetChanged()
            }
        }

        // Cek status daftar (agar pesan "kosong" muncul jika perlu)
        checkListEmpty()
    }

    // ... (Fungsi scheduleReminderWorker tidak berubah) ...
    private fun scheduleReminderWorker(delay: Long, message: String): UUID {
        val workId = UUID.randomUUID()
        val workData = Data.Builder()
            .putString(ReminderWorker.KEY_MESSAGE, message)
            .build()
        val workRequest = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workData)
            .setId(workId)
            .build()
        WorkManager.getInstance(this).enqueue(workRequest)
        return workId
    }


    // ... (Fungsi askNotificationPermission dan createNotificationChannel tidak berubah) ...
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
            val notificationManager: NotificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
}