package com.example.pickupwidget.ui

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.pickupwidget.R
import com.example.pickupwidget.data.PickupItem
import com.example.pickupwidget.databinding.ItemPickupBinding
import com.example.pickupwidget.widget.WidgetRenderer

class PickupAdapter(
    private val onToggle: (PickupItem) -> Unit,
    private val onDelete: (PickupItem) -> Unit
) : RecyclerView.Adapter<PickupAdapter.ViewHolder>() {

    private var items: List<PickupItem> = emptyList()

    fun submitList(newItems: List<PickupItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemPickupBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(private val binding: ItemPickupBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: PickupItem) {
            val ctx = binding.root.context
            val picked = item.picked

            binding.root.setBackgroundResource(
                if (picked) R.drawable.bg_card_picked else R.drawable.bg_card
            )
            binding.ivStatus.setImageResource(
                if (picked) R.drawable.ic_ring_picked else R.drawable.ic_ring_pending
            )

            binding.tvCode.text = item.code
            binding.tvCode.setTextColor(
                ctx.getColor(if (picked) R.color.text_picked else R.color.text_primary)
            )
            // 已取：取件码加删除线，整体置灰
            binding.tvCode.paintFlags = if (picked) {
                binding.tvCode.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            } else {
                binding.tvCode.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            }

            binding.tvMeta.text = "${item.station} · ${WidgetRenderer.formatTime(item.receivedAt)}"
            binding.tvMeta.setTextColor(
                ctx.getColor(if (picked) R.color.text_picked else R.color.text_secondary)
            )

            binding.tvSource.text = if (item.brand.isBlank()) "" else "来源：${item.brand}"
            binding.tvSource.setTextColor(
                ctx.getColor(if (picked) R.color.text_picked else R.color.text_muted)
            )

            binding.btnToggle.setText(
                if (picked) R.string.action_restore else R.string.action_mark_picked
            )
            binding.btnToggle.setBackgroundResource(
                if (picked) R.drawable.bg_pill_green else R.drawable.bg_chip
            )
            binding.btnToggle.setTextColor(
                ctx.getColor(if (picked) R.color.green else R.color.text_secondary)
            )
            binding.btnToggle.setOnClickListener { onToggle(item) }
            binding.ivStatus.setOnClickListener { onToggle(item) }
            binding.btnDelete.setOnClickListener { onDelete(item) }
        }
    }
}
