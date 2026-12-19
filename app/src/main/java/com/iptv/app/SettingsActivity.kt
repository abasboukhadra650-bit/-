package com.iptv.app

import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.widget.*
import androidx.fragment.app.FragmentActivity

class SettingsActivity : FragmentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(100, 60, 100, 60) }
        fun text(t: String, size: Float = 18f) = TextView(this).apply {
            text = t; textSize = size; setTextColor(Color.WHITE); setPadding(0, 24, 0, 4)
        }.also { col.addView(it) }
        fun choice(items: Array<String>, get: () -> Int, set: (Int) -> Unit) {
            val btn = Button(this); btn.text = items[get().coerceIn(0, items.size - 1)]
            btn.setOnClickListener {
                AlertDialog.Builder(this).setSingleChoiceItems(items, get()) { d, w -> set(w); btn.text = items[w]; d.dismiss() }.show()
            }
            col.addView(btn)
        }
        text("Abibis — الجودة والصوت", 32f)
        text("الجودة / الصبيب")
        choice(arrayOf("تلقائي (كيتأقلم مع الصبيب)", "توفير الصبيب (480p)", "أعلى جودة (حتى 4K)", "صبيب ضعيف بزاف (360p + بافر كبير)"), { Store.quality }, { Store.quality = it })
        text("لغة الصوت المفضلة")
        choice(arrayOf("الدارجة المغربية ثم العربية", "العربية", "Français", "English"), { Store.audio }, { Store.audio = it })
        Button(this).apply {
            text = "حفظ"
            setOnClickListener { Toast.makeText(this@SettingsActivity, "تم الحفظ", Toast.LENGTH_SHORT).show(); finish() }
        }.also { col.addView(it) }
        setContentView(ScrollView(this).apply { addView(col) })
    }
}
