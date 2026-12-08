package com.niklan.moskiller

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView

data class TopJugadorItem(
    val uid: String,
    val nombre: String,
    val recordInfinito: Long
)

class LeaderboardAdapter(
    private val currentUid: String?
) : RecyclerView.Adapter<LeaderboardAdapter.TopViewHolder>() {

    private val items = mutableListOf<TopJugadorItem>()

    fun submitList(nuevaLista: List<TopJugadorItem>) {
        items.clear()
        items.addAll(nuevaLista)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TopViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_leaderboard, parent, false)
        return TopViewHolder(view)
    }

    override fun onBindViewHolder(holder: TopViewHolder, position: Int) {
        val item = items[position]
        val rank = position + 1
        val context = holder.itemView.context

        holder.tvPosicion.text = "#$rank"
        holder.tvNombre.text = if (item.uid == currentUid) "${item.nombre} (Tú)" else item.nombre
        holder.tvPuntaje.text = "${item.recordInfinito} pts"

        val rankColor = when (rank) {
            1 -> Color.parseColor("#FFD700")
            2 -> Color.parseColor("#E2E8F0")
            3 -> Color.parseColor("#E07A5F")
            else -> ContextCompat.getColor(context, R.color.jungle_river)
        }
        holder.tvPosicion.setTextColor(rankColor)

        if (item.uid == currentUid) {
            holder.card.strokeColor = ContextCompat.getColor(context, R.color.jungle_sand)
            holder.card.strokeWidth = (2 * context.resources.displayMetrics.density).toInt()
            holder.card.setCardBackgroundColor(ContextCompat.getColor(context, R.color.jungle_navy_card))
        } else {
            holder.card.strokeColor = Color.parseColor("#334155")
            holder.card.strokeWidth = (1 * context.resources.displayMetrics.density).toInt()
            holder.card.setCardBackgroundColor(ContextCompat.getColor(context, R.color.jungle_navy))
        }
    }

    override fun getItemCount(): Int = items.size

    class TopViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val card: MaterialCardView = view.findViewById(R.id.cardLeaderboardItem)
        val tvPosicion: TextView = view.findViewById(R.id.tvPosicionTop)
        val tvNombre: TextView = view.findViewById(R.id.tvNombreTop)
        val tvPuntaje: TextView = view.findViewById(R.id.tvPuntajeTop)
    }
}
