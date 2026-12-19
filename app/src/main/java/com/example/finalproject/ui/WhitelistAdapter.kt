package com.example.finalproject.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.view.LayoutInflater
import android.view.View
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

    companion object {
        private val iconCache = LruCache<String, Drawable>(128)

        private fun getCachedAppIcon(context: Context, packageName: String): Drawable? {
            iconCache.get(packageName)?.let { return it }
            val loaded = runCatching {
                context.packageManager.getApplicationIcon(packageName)
            }.getOrNull()
            if (loaded != null) {
                iconCache.put(packageName, loaded)
            }
            return loaded
        }
    }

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

            val installedIcon = if (item.isInstalled) {
                getCachedAppIcon(context, item.packageName)
            } else {
                null
            }

            if (installedIcon != null) {
                binding.ivAppIcon.setImageDrawable(installedIcon)
                binding.ivAppIcon.visibility = View.VISIBLE
                binding.tvAppIcon.visibility = View.GONE
            } else {
                binding.ivAppIcon.visibility = View.GONE
                binding.tvAppIcon.visibility = View.VISIBLE

                val (monogram, bgColorRes) = when (item.packageName) {
                    "jp.naver.line.android" -> "L" to R.color.app_line
                    "com.google.android.gm" -> "M" to R.color.app_gmail
                    "com.instagram.android" -> "IG" to R.color.app_instagram
                    "com.discord" -> "D" to R.color.brand_primary
                    "com.google.android.apps.messaging" -> "訊" to R.color.accent_emerald
                    "com.shopee.tw" -> "蝦" to R.color.accent_amber
                    else -> item.appName.firstOrNull()?.uppercase() to R.color.text_secondary
                }

                binding.tvAppIcon.text = monogram ?: "A"
                ViewCompat.setBackgroundTintList(
                    binding.tvAppIcon,
                    ColorStateList.valueOf(ContextCompat.getColor(context, bgColorRes))
                )
            }

            binding.switchWhitelist.setOnCheckedChangeListener { _, isChecked ->
                item.isEnabled = isChecked
                onToggleChanged(item, isChecked)
            }
        }
    }
}
