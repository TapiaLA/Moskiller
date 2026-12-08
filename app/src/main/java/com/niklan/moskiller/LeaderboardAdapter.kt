package com.niklan.moskiller

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView

data class TopJugadorItem(
    val uid: String,
    val nombre: String,
    val recordInfinito: Long,
    val skinId: String = PrefsHelper.SKIN_MEOWL_CLASICO
)

class LeaderboardAdapter(
    private val currentUid: String?
) : ListAdapter<TopJugadorItem, LeaderboardAdapter.TopViewHolder>(DiffCallback) {

    private var lastAnimatedPosition = -1
    private val decelerateInterpolator = DecelerateInterpolator()

    fun resetAnimations() {
        lastAnimatedPosition = -1
    }

    companion object {
        private val COLOR_RANK_1 = Color.parseColor("#FFD700")
        private val COLOR_RANK_2 = Color.parseColor("#E2E8F0")
        private val COLOR_RANK_3 = Color.parseColor("#E07A5F")

        private object DiffCallback : DiffUtil.ItemCallback<TopJugadorItem>() {
            override fun areItemsTheSame(oldItem: TopJugadorItem, newItem: TopJugadorItem): Boolean =
                oldItem.uid == newItem.uid

            override fun areContentsTheSame(oldItem: TopJugadorItem, newItem: TopJugadorItem): Boolean =
                oldItem == newItem
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TopViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_leaderboard, parent, false)
        return TopViewHolder(view)
    }

    override fun onBindViewHolder(holder: TopViewHolder, position: Int) {
        val item = getItem(position)
        val rank = position + 1
        val context = holder.itemView.context

        holder.tvPosicion.text = "#$rank"
        holder.tvNombre.text = if (item.uid == currentUid) "${item.nombre} (Tú)" else item.nombre
        holder.tvPuntaje.text = "${item.recordInfinito} pts"

        val rankColor = when (rank) {
            1 -> COLOR_RANK_1
            2 -> COLOR_RANK_2
            3 -> COLOR_RANK_3
            else -> ContextCompat.getColor(context, R.color.mil_text)
        }
        holder.tvPosicion.setTextColor(rankColor)

        val medalRes = when (rank) {
            1 -> R.drawable.ic_medal_gold
            2 -> R.drawable.ic_medal_silver
            3 -> R.drawable.ic_medal_bronze
            else -> 0
        }
        if (medalRes != 0) {
            holder.tvPosicion.visibility = View.GONE
            holder.ivMedallaTop.visibility = View.VISIBLE
            holder.ivMedallaTop.setImageResource(medalRes)
            holder.ivMedallaTop.contentDescription = "Puesto $rank"
        } else {
            holder.tvPosicion.visibility = View.VISIBLE
            holder.ivMedallaTop.visibility = View.GONE
            holder.ivMedallaTop.contentDescription = null
        }

        PrefsHelper.aplicarTinteSkinMeowl(context, holder.ivAvatarTop, item.skinId)
        MeowlSkins.aplicarMarco(holder.ivAvatarTop, item.skinId)

        // Fila del jugador actual: placa con filo dorado; resto: placa hundida de metal
        holder.layoutRow.setBackgroundResource(
            if (item.uid == currentUid) R.drawable.mil_comp_row_highlight else R.drawable.bg_panel_inset
        )

        holder.itemView.animate().setStartDelay(0L)
        holder.itemView.animate().cancel()
        if (PrefsHelper.isEfectosActivos(context) && position > lastAnimatedPosition) {
            lastAnimatedPosition = position
            val offsetPx = 18f * context.resources.displayMetrics.density
            holder.itemView.alpha = 0f
            holder.itemView.translationY = offsetPx
            holder.itemView.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(minOf(position, 10) * 60L)
                .setDuration(310L)
                .setInterpolator(decelerateInterpolator)
                .start()
        } else {
            holder.itemView.animate().setStartDelay(0L)
            holder.itemView.alpha = 1f
            holder.itemView.translationY = 0f
        }
    }

    override fun onViewDetachedFromWindow(holder: TopViewHolder) {
        holder.itemView.animate().setStartDelay(0L)
        holder.itemView.animate().cancel()
        holder.itemView.alpha = 1f
        holder.itemView.translationY = 0f
        super.onViewDetachedFromWindow(holder)
    }

    override fun onViewRecycled(holder: TopViewHolder) {
        holder.itemView.animate().setStartDelay(0L)
        holder.itemView.animate().cancel()
        holder.itemView.alpha = 1f
        holder.itemView.translationY = 0f
        super.onViewRecycled(holder)
    }

    class TopViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val card: MaterialCardView = view.findViewById(R.id.cardLeaderboardItem)
        val layoutRow: View = view.findViewById(R.id.layoutLeaderboardRow)
        val tvPosicion: TextView = view.findViewById(R.id.tvPosicionTop)
        val ivMedallaTop: ImageView = view.findViewById(R.id.ivMedallaTop)
        val ivAvatarTop: ImageView = view.findViewById(R.id.ivAvatarTop)
        val tvNombre: TextView = view.findViewById(R.id.tvNombreTop)
        val tvPuntaje: TextView = view.findViewById(R.id.tvPuntajeTop)
    }
}
