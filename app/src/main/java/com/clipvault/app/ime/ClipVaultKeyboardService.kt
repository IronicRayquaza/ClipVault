package com.clipvault.app.ime

import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.clipvault.app.R
import com.clipvault.app.data.ClipboardItem
import com.clipvault.app.data.ClipboardRepository
import com.clipvault.app.service.ClipboardListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import androidx.core.view.inputmethod.EditorInfoCompat
import android.content.ClipDescription
import androidx.core.content.FileProvider
import java.io.File
import com.clipvault.app.data.ClipType

/**
 * The actual keyboard. Holds a standard QWERTY view plus a clipboard history
 * panel (toggled via a dedicated key), similar to Samsung Keyboard's clipboard tab.
 */
class ClipVaultKeyboardService : InputMethodService() {

    private lateinit var repository: ClipboardRepository
    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())

    private var clipboardAdapter: ClipboardHistoryAdapter? = null
    private var showingClipboardPanel = false

    override fun onCreate() {
        setTheme(R.style.Theme_ClipVault)
        super.onCreate()
        repository = ClipboardRepository(applicationContext)
        // Keep the listener running while this keyboard is the active IME.
        val intent = Intent(this, ClipboardListenerService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }

    override fun onCreateInputView(): View {
        val themedContext = ContextThemeWrapper(this, R.style.Theme_ClipVault)
        val view = LayoutInflater.from(themedContext).inflate(R.layout.keyboard_view, null)

        val clipboardToggle = view.findViewById<View>(R.id.btn_clipboard_toggle)
        val keyboardContainer = view.findViewById<LinearLayout>(R.id.standard_keyboard_container)
        val clipboardPanel = view.findViewById<View>(R.id.clipboard_panel)
        val recyclerView = clipboardPanel.findViewById<RecyclerView>(R.id.clipboard_recycler)

        recyclerView.layoutManager = LinearLayoutManager(themedContext)
        clipboardAdapter = ClipboardHistoryAdapter(
            onItemClick = { item -> pasteItem(item) },
            onPinClick = { item -> togglePin(item) },
            onDeleteClick = { item -> deleteItem(item) },
            onEditTagsClick = { item ->
                android.widget.Toast.makeText(themedContext, "Open ClipVault app to edit tags", android.widget.Toast.LENGTH_SHORT).show()
            }
        )
        recyclerView.adapter = clipboardAdapter

        clipboardToggle.setOnClickListener {
            showingClipboardPanel = !showingClipboardPanel
            keyboardContainer.visibility = if (showingClipboardPanel) View.GONE else View.VISIBLE
            clipboardPanel.visibility = if (showingClipboardPanel) View.VISIBLE else View.GONE
            if (showingClipboardPanel) observeHistory()
        }

        setupKeyboardKeys(keyboardContainer)

        return view
    }

    private fun dpToPx(dp: Int, context: Context): Int {
        return (dp * context.resources.displayMetrics.density).toInt()
    }

    private fun setupKeyboardKeys(container: LinearLayout) {
        val rows = listOf(
            listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
            listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
            listOf("z", "x", "c", "v", "b", "n", "m", "⌫"),
            listOf("Space", "↵")
        )

        val context = container.context
        container.removeAllViews()

        for (row in rows) {
            val rowLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
                gravity = Gravity.CENTER
            }

            for (key in row) {
                val button = com.google.android.material.button.MaterialButton(context).apply {
                    text = key
                    isAllCaps = false
                    val weight = if (key == "Space") 4f else if (key == "⌫" || key == "↵") 1.5f else 1f
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        weight
                    ).apply {
                        val margin = dpToPx(2, context)
                        setMargins(margin, margin, margin, margin)
                    }
                    setPadding(0, 0, 0, 0)
                    textSize = 18f
                    cornerRadius = dpToPx(6, context)
                    setBackgroundColor(android.graphics.Color.parseColor("#3A3A3C"))
                    setTextColor(android.graphics.Color.WHITE)
                    
                    setOnClickListener {
                        val ic = currentInputConnection ?: return@setOnClickListener
                        when (key) {
                            "⌫" -> {
                                ic.deleteSurroundingText(1, 0)
                            }
                            "↵" -> {
                                ic.commitText("\n", 1)
                            }
                            "Space" -> {
                                ic.commitText(" ", 1)
                            }
                            else -> {
                                ic.commitText(key, 1)
                            }
                        }
                    }
                }
                rowLayout.addView(button)
            }
            container.addView(rowLayout)
        }
    }

    private fun observeHistory() {
        serviceScope.launch {
            repository.observeRecent(100).collect { items ->
                clipboardAdapter?.submitList(items)
            }
        }
    }

    private fun pasteItem(item: ClipboardItem) {
        if (item.type == ClipType.IMAGE) {
            try {
                val file = File(item.content)
                if (!file.exists()) {
                    android.widget.Toast.makeText(this, "Image file not found", android.widget.Toast.LENGTH_SHORT).show()
                    return
                }

                val contentUri = FileProvider.getUriForFile(
                    this,
                    "com.clipvault.app.fileprovider",
                    file
                )

                val description = ClipDescription("Clipboard Image", arrayOf("image/jpeg", "image/png"))
                val inputContentInfo = InputContentInfoCompat(contentUri, description, null)

                val connection = currentInputConnection ?: return
                val editorInfo = currentInputEditorInfo ?: return

                var flags = 0
                if (Build.VERSION.SDK_INT >= 25) {
                    flags = flags or InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION
                }

                val supportedMimeTypes = EditorInfoCompat.getContentMimeTypes(editorInfo)
                var isSupported = false
                for (mimeType in supportedMimeTypes) {
                    if (ClipDescription.compareMimeTypes(mimeType, "image/jpeg") ||
                        ClipDescription.compareMimeTypes(mimeType, "image/png") ||
                        ClipDescription.compareMimeTypes(mimeType, "image/*")) {
                        isSupported = true
                        break
                    }
                }

                if (isSupported) {
                    InputConnectionCompat.commitContent(connection, editorInfo, inputContentInfo, flags, null)
                } else {
                    // Fallback: Copy to system clipboard
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    val clip = android.content.ClipData.newUri(contentResolver, "Copied Image", contentUri)
                    clipboard.setPrimaryClip(clip)
                    android.widget.Toast.makeText(
                        this,
                        "App doesn't support image insert. Image copied; try pasting manually.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                android.widget.Toast.makeText(this, "Failed to paste image: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
            }
        } else {
            currentInputConnection?.commitText(item.content, 1)
        }
    }

    private fun togglePin(item: ClipboardItem) {
        serviceScope.launch { repository.pin(item.id, !item.pinned) }
    }

    private fun deleteItem(item: ClipboardItem) {
        serviceScope.launch { repository.delete(item.id) }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        showingClipboardPanel = false
    }

    override fun onDestroy() {
        serviceScope.coroutineContext[Job]?.cancel()
        super.onDestroy()
    }
}
