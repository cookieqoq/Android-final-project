package com.example.finalproject.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.finalproject.R
import com.example.finalproject.databinding.ItemWhitelistAppBinding
import com.example.finalproject.model.AppWhitelistItem

class WhitelistAdapter(
    private var items: List<AppWhitelistItem>,
    private val onToggleChanged: (AppWhitelistItem, Boolean) -> Unit
) : RecyclerView.Adapter<WhitelistAdapter.WhitelistViewHolder>() {

    fun updateItems(newItems: List<AppWhitelistItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): WhitelistViewHolder {
        val binding = ItemWhitelistAppBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return WhitelistViewHolder(binding)
    }

    override fun onBindViewHolder(holder: WhitelistViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class WhitelistViewHolder(private val binding: ItemWhitelistAppBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: AppWhitelistItem) {
            val context = binding.root.context
            binding.tvAppName.text = item.appName
            binding.tvPackageName.text = item.packageName
            binding.switchWhitelist.setOnCheckedChangeListener(null)
            binding.switchWhitelist.isChecked = item.isEnabled

            val (monogram, bgColorRes) = when (item.appName) {
                "LINE" -> "L" to R.color.app_line
                "Gmail" -> "M" to R.color.app_gmail
                "Instagram" -> "IG" to R.color.app_instagram
                else -> "A" to R.color.brand_primary
            }

            binding.tvAppIcon.text = monogram
            ViewCompat.setBackgroundTintList(
                binding.tvAppIcon,
                ColorStateList.valueOf(ContextCompat.getColor(context, bgColorRes))
            )

            binding.switchWhitelist.setOnCheckedChangeListener { _, isChecked ->
                item.isEnabled = isChecked
                onToggleChanged(item, isChecked)
            }
        }
    }
}
