package com.example.pickupwidget.ui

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
            binding.ivStatus.setImageResource(
                if (item.picked) R.drawable.ic_ring_picked else R.drawable.ic_ring_pending
            )
            binding.tvCode.text = item.code
            binding.tvCode.setTextColor(
                ctx.getColor(if (item.picked) R.color.text_picked else R.color.text_primary)
            )
            binding.tvMeta.text = "${item.station} · ${WidgetRenderer.formatTime(item.receivedAt)}"
            binding.tvSource.text = "来源：${item.brand}"
            binding.btnToggle.setText(
                if (item.picked) R.string.action_restore else R.string.action_mark_picked
            )
            binding.btnToggle.setOnClickListener { onToggle(item) }
            binding.btnDelete.setOnClickListener { onDelete(item) }
        }
    }
}
