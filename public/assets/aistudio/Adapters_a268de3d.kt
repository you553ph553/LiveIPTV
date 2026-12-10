package com.liveiptv.app

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

// ---------- Lignes de chaînes (liste verticale rapide) ----------

class ChannelAdapter(
    private val onClick: (Int, Channel) -> Unit,
    private val onLong: ((Channel) -> Unit)? = null
) : RecyclerView.Adapter<ChannelAdapter.VH>() {

    private var items: List<Channel> = emptyList()

    /** true pendant le défilement : on évite de charger de nouveaux logos. */
    var scrolling = false

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val logo: ImageView = v.findViewById(R.id.chLogo)
        val name: TextView = v.findViewById(R.id.chName)
        val group: TextView = v.findViewById(R.id.chGroup)
        val star: ImageView = v.findViewById(R.id.chStar)
    }

    fun submit(list: List<Channel>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_channel, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val c = items[position]
        holder.name.text = c.name
        holder.group.text = c.group
        holder.star.visibility = if (Repo.isFav(c.url)) View.VISIBLE else View.GONE
        bindLogo(holder.logo, c.logo, scrolling)
        holder.itemView.setOnClickListener { onClick(holder.bindingAdapterPosition, c) }
        val ol = onLong
        holder.itemView.setOnLongClickListener {
            if (ol != null) {
                ol(c)
                true
            } else {
                false
            }
        }
    }
}

// ---------- Catégories ----------

class Cat(val label: String, val count: Int, val kind: Int, val group: String?)

class CatAdapter(private val onPick: (Int) -> Unit) : RecyclerView.Adapter<CatAdapter.VH>() {
    private var items: List<Cat> = emptyList()
    var selected = 0

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val name: TextView = v.findViewById(R.id.grName)
        val count: TextView = v.findViewById(R.id.grCount)
    }

    fun submit(list: List<Cat>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_group, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val c = items[position]
        holder.name.text = c.label
        holder.count.text = c.count.toString()
        holder.itemView.isSelected = position == selected
        holder.itemView.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos >= 0) {
                val old = selected
                selected = pos
                notifyItemChanged(old)
                notifyItemChanged(pos)
                onPick(pos)
            }
        }
    }
}

// ---------- Cartes horizontales (accueil) ----------

class CardItem(val title: String, val sub: String, val img: String?, val iconRes: Int, val payload: Any?)

class CardAdapter(
    private val onClick: (CardItem) -> Unit,
    private val onLong: ((CardItem) -> Unit)? = null
) : RecyclerView.Adapter<CardAdapter.VH>() {

    private var items: List<CardItem> = emptyList()

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val img: ImageView = v.findViewById(R.id.cardImg)
        val title: TextView = v.findViewById(R.id.cardTitle)
        val sub: TextView = v.findViewById(R.id.cardSub)

        init {
            v.focusAnim(1.07f)
        }
    }

    fun submit(list: List<CardItem>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_card, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val c = items[position]
        holder.title.text = c.title
        holder.sub.text = c.sub
        holder.sub.visibility = if (c.sub.isEmpty()) View.GONE else View.VISIBLE
        if (!c.img.isNullOrEmpty()) {
            bindLogo(holder.img, c.img)
        } else if (c.payload is Channel) {
            bindLogo(holder.img, null)
        } else {
            holder.img.setImageResource(c.iconRes)
        }
        holder.itemView.setOnClickListener { onClick(c) }
        val ol = onLong
        holder.itemView.setOnLongClickListener {
            if (ol != null) {
                ol(c)
                true
            } else {
                false
            }
        }
    }
}

// ---------- Lignes génériques (texte) ----------

class RowAdapter<T>(
    private val title: (T) -> String,
    private val subtitle: (T) -> String,
    private val onClick: (T) -> Unit,
    private val onLong: ((T) -> Unit)? = null
) : RecyclerView.Adapter<RowAdapter.VH>() {

    private var items: List<T> = emptyList()

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val t: TextView = v.findViewById(R.id.rowTitle)
        val s: TextView = v.findViewById(R.id.rowSub)
    }

    fun submit(list: List<T>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_row, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.t.text = title(item)
        val sub = subtitle(item)
        holder.s.text = sub
        holder.s.visibility = if (sub.isEmpty()) View.GONE else View.VISIBLE
        holder.itemView.setOnClickListener { onClick(item) }
        val ol = onLong
        holder.itemView.setOnLongClickListener {
            if (ol != null) {
                ol(item)
                true
            } else {
                false
            }
        }
    }
}
