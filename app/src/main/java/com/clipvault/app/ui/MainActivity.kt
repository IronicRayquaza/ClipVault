package com.clipvault.app.ui

import android.os.Bundle
import android.provider.Settings
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.clipvault.app.R
import com.clipvault.app.data.ClipboardItem
import com.clipvault.app.data.ClipType
import com.clipvault.app.data.ClipboardRepository
import com.clipvault.app.ime.ClipboardHistoryAdapter
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var repository: ClipboardRepository
    private lateinit var adapter: ClipboardHistoryAdapter

    private lateinit var etSearch: EditText
    private lateinit var chipGroupFilters: ChipGroup
    private lateinit var spinnerTags: Spinner
    private lateinit var spinnerSort: Spinner

    private var queryJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        repository = ClipboardRepository(applicationContext)

        // Initialize UI views
        etSearch = findViewById(R.id.et_search)
        chipGroupFilters = findViewById(R.id.chip_group_filters)
        spinnerTags = findViewById(R.id.spinner_tags)
        spinnerSort = findViewById(R.id.spinner_sort)

        val recycler = findViewById<RecyclerView>(R.id.history_recycler)
        recycler.layoutManager = LinearLayoutManager(this)

        adapter = ClipboardHistoryAdapter(
            onItemClick = { item ->
                if (item.type != ClipType.IMAGE) {
                    val clipboard = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    val clip = android.content.ClipData.newPlainText("Copied Text", item.content)
                    clipboard.setPrimaryClip(clip)
                    android.widget.Toast.makeText(this, "Copied to clipboard", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    android.widget.Toast.makeText(this, "Image selected", android.widget.Toast.LENGTH_SHORT).show()
                }
            },
            onPinClick = { item -> lifecycleScope.launch { repository.pin(item.id, !item.pinned) } },
            onDeleteClick = { item -> lifecycleScope.launch { repository.delete(item.id) } },
            onEditTagsClick = { item -> showEditTagsDialog(item) }
        )
        recycler.adapter = adapter

        // Setup Sort Spinner Options
        val sortOptions = listOf("Newest first", "Oldest first", "Alphabetical")
        val sortAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, sortOptions)
        sortAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerSort.adapter = sortAdapter

        // Populate Tag Spinner dynamically from database tags
        lifecycleScope.launch {
            repository.observeAllTags().collect { tags ->
                val list = mutableListOf("All Tags")
                list.addAll(tags)
                val tagAdapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_item, list)
                tagAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                
                // Retain selection if possible
                val selected = spinnerTags.selectedItem?.toString()
                spinnerTags.adapter = tagAdapter
                selected?.let {
                    val index = list.indexOf(it)
                    if (index >= 0) spinnerTags.setSelection(index)
                }
            }
        }

        // Setup Action Listeners
        etSearch.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                updateQuery()
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        chipGroupFilters.setOnCheckedChangeListener { _, _ ->
            updateQuery()
        }

        val selectionListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                updateQuery()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        spinnerTags.onItemSelectedListener = selectionListener
        spinnerSort.onItemSelectedListener = selectionListener

        findViewById<android.widget.Button>(R.id.btn_enable_keyboard).setOnClickListener {
            startActivity(android.content.Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }

        // Run the initial query
        updateQuery()
    }

    private fun updateQuery() {
        val query = etSearch.text.toString()
        val type = when (chipGroupFilters.checkedChipId) {
            R.id.chip_text -> ClipType.TEXT
            R.id.chip_links -> ClipType.LINK
            R.id.chip_images -> ClipType.IMAGE
            else -> null
        }
        val pinned = if (chipGroupFilters.checkedChipId == R.id.chip_pinned) true else null
        val tag = spinnerTags.selectedItem?.toString()?.let { if (it == "All Tags") null else it }
        val sort = when (spinnerSort.selectedItemPosition) {
            0 -> "NEWEST"
            1 -> "OLDEST"
            2 -> "ALPHA"
            else -> "NEWEST"
        }

        queryJob?.cancel()
        queryJob = lifecycleScope.launch {
            repository.queryItems(query, type, pinned, tag, sort).collect { items ->
                adapter.submitList(items)
            }
        }
    }

    private fun showEditTagsDialog(item: ClipboardItem) {
        val container = android.widget.FrameLayout(this)
        val input = EditText(this).apply {
            setText(item.tags)
            setHint("Work, Personal, Notes...")
            // Set margins
            val lp = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                val margin = (16 * resources.displayMetrics.density).toInt()
                setMargins(margin, margin / 2, margin, margin / 2)
            }
            layoutParams = lp
        }
        container.addView(input)

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Edit Tags")
            .setMessage("Enter comma-separated tags for this item:")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val entered = input.text.toString()
                val cleaned = entered.split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString(",")
                lifecycleScope.launch {
                    repository.updateTags(item.id, cleaned)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
