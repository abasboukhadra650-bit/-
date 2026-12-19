package com.iptv.app

import android.view.ViewGroup
import android.widget.ImageView
import androidx.leanback.widget.ImageCardView
import androidx.leanback.widget.Presenter
import com.bumptech.glide.Glide

class CardPresenter : Presenter() {
    override fun onCreateViewHolder(parent: ViewGroup): ViewHolder {
        val v = ImageCardView(parent.context).apply {
            isFocusable = true; isFocusableInTouchMode = true
            setInfoAreaBackgroundColor(0xFF0B3D4D.toInt())
        }
        return ViewHolder(v)
    }

    override fun onBindViewHolder(vh: ViewHolder, item: Any) {
        val m = item as Media; val v = vh.view as ImageCardView
        v.titleText = m.title
        v.contentText = (if (Store.isFav(m)) "★ " else "") + (m.info ?: "")
        val wide = m.kind == Kind.LIVE || m.kind == Kind.ACTION
        v.setMainImageDimensions(if (wide) 313 else 240, if (wide) 176 else 360)
        v.setMainImageScaleType(if (m.kind == Kind.LIVE) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP)
        v.mainImageView?.setBackgroundColor(0xFF2A2A2A.toInt())
        if (m.image.isNullOrBlank()) { v.mainImageView?.let { Glide.with(v.context).clear(it); it.setImageDrawable(null) } }
        else v.mainImageView?.let { Glide.with(v.context).load(m.image).into(it) }
    }

    override fun onUnbindViewHolder(vh: ViewHolder) {
        val v = vh.view as ImageCardView
        v.mainImageView?.let { Glide.with(v.context).clear(it) }
    }
}
