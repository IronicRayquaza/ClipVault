package com.clipvault.app.ime

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.net.Uri
import java.io.File
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.clipvault.app.R
import com.clipvault.app.data.ClipboardItem
import com.clipvault.app.data.ClipType

class ClipboardHistoryAdapter(
    private val onItemClick: (ClipboardItem) -> Unit,
    private val onPinClick: (ClipboardItem) -> Unit,
    private val onDeleteClick: (ClipboardItem) -> Unit,
    private val onEditTagsClick: (ClipboardItem) -> Unit
) : ListAdapter<ClipboardItem, ClipboardHistoryAdapter.ViewHolder>(DIFF) {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val text: TextView = view.findViewById(R.id.item_text)
        val image: ImageView = view.findViewById(R.id.item_image)
        val tags: TextView = view.findViewById(R.id.item_tags)
        val editTagsBtn: ImageButton = view.findViewById(R.id.item_edit_tags)
        val pinBtn: ImageButton = view.findViewById(R.id.item_pin)
        val deleteBtn: ImageButton = view.findViewById(R.id.item_delete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, position: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_clipboard_entry, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        
        if (item.type == ClipType.IMAGE) {
            holder.text.visibility = View.GONE
            holder.image.visibility = View.VISIBLE
            try {
                holder.image.setImageURI(Uri.fromFile(File(item.content)))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        } else {
            holder.image.visibility = View.GONE
            holder.text.visibility = View.VISIBLE
            holder.text.text = item.content
        }

        if (item.tags.isNotEmpty()) {
            holder.tags.visibility = View.VISIBLE
            holder.tags.text = "Tags: ${item.tags}"
        } else {
            holder.tags.visibility = View.GONE
        }

        holder.pinBtn.alpha = if (item.pinned) 1.0f else 0.4f
        holder.itemView.setOnClickListener { onItemClick(item) }
        holder.pinBtn.setOnClickListener { onPinClick(item) }
        holder.deleteBtn.setOnClickListener { onDeleteClick(item) }
        holder.editTagsBtn.setOnClickListener { onEditTagsClick(item) }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<ClipboardItem>() {
            override fun areItemsTheSame(old: ClipboardItem, new: ClipboardItem) = old.id == new.id
            override fun areContentsTheSame(old: ClipboardItem, new: ClipboardItem) = old == new
        }
    }
}
