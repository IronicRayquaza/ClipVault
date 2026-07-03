package com.clipvault.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.clipvault.app.data.ClipType
import com.clipvault.app.data.ClipboardRepository
import kotlinx.coroutines.launch

/**
 * NOTE on Android 10+ behavior: background apps generally cannot read clipboard
 * contents unless they are the focused/default IME or are themselves in the
 * foreground. This service is most reliable when running while ClipVaultKeyboardService
 * (the IME) is the active input method, since the IME counts as "in focus".
 * It's started from the IME's onCreate/onStartInputView and stopped when the IME hides.
 */
class ClipboardListenerService : LifecycleService() {

    private lateinit var clipboardManager: ClipboardManager
    private lateinit var repository: ClipboardRepository

    private val listener = ClipboardManager.OnPrimaryClipChangedListener {
        handleClipChange()
    }

    override fun onCreate() {
        super.onCreate()
        repository = ClipboardRepository(applicationContext)
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboardManager.addPrimaryClipChangedListener(listener)
        startForeground(NOTIFICATION_ID, buildNotification())
    }

    private fun handleClipChange() {
        val clip = clipboardManager.primaryClip ?: return
        if (clip.itemCount == 0) return
        val item = clip.getItemAt(0)

        lifecycleScope.launch {
            // 1. Text / Link
            item.text?.toString()?.let { text ->
                val type = if (text.startsWith("http://") || text.startsWith("https://")) {
                    ClipType.LINK
                } else {
                    ClipType.TEXT
                }
                repository.capture(type, text)
                return@launch
            }

            // 2. Image URI
            item.uri?.let { uri ->
                val contentResolver = applicationContext.contentResolver
                val mimeType = contentResolver.getType(uri)
                if (mimeType != null && mimeType.startsWith("image/")) {
                    try {
                        val imagesDir = java.io.File(filesDir, "clip_images")
                        if (!imagesDir.exists()) {
                            imagesDir.mkdirs()
                        }
                        val localFile = java.io.File(imagesDir, "clip_${System.currentTimeMillis()}.jpg")
                        contentResolver.openInputStream(uri)?.use { input ->
                            localFile.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                        repository.capture(ClipType.IMAGE, localFile.absolutePath)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    private fun buildNotification(): Notification {
        val channelId = "clipvault_capture"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                channelId, "Clipboard capture", NotificationManager.IMPORTANCE_MIN
            )
            manager.createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("ClipVault is saving your clipboard")
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    override fun onDestroy() {
        clipboardManager.removePrimaryClipChangedListener(listener)
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 1001
    }
}
