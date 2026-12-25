package com.statuslab.living

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.content.res.ColorStateList
import android.widget.CompoundButton

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("statuslab_settings", MODE_PRIVATE) }
    private lateinit var previewCapsule: TextView
    private lateinit var alphaLabel: TextView
    private lateinit var radiusLabel: TextView
    private lateinit var speedLabel: TextView
    private var alpha = 72
    private var radius = 24
    private var speed = 100
    private var highlight = true
    private var capsuleEnabled = true
    private val bg = Color.rgb(10, 16, 28)
    private val panel = Color.rgb(22, 31, 48)
    private val muted = Color.rgb(158, 174, 198)
    private val accent = Color.rgb(111, 194, 255)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        alpha = prefs.getInt("alpha", 72)
        radius = prefs.getInt("radius", 24)
        speed = prefs.getInt("speed", 100)
        highlight = prefs.getBoolean("highlight", true)
        capsuleEnabled = prefs.getBoolean("capsule", true)
        buildUi()
        updatePreview()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(20), dp(18), dp(20), dp(28))
        }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        content.addView(text("STATUSLAB", 12f, accent, true).apply { letterSpacing = .22f })
        content.addView(text("Living Interface", 30f, Color.WHITE, true))
        content.addView(text("液态玻璃 · StatusLab 0.7.0 Layout Preview", 13f, muted, false))
        content.addView(space(18))

        val previewCard = card()
        previewCard.addView(text("实时外观预览", 14f, muted, true))
        val preview = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(26), dp(12), dp(26))
            background = rounded(Color.rgb(30, 43, 65), 24)
        }
        previewCapsule = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        preview.addView(previewCapsule)
        previewCard.addView(space(12))
        previewCard.addView(preview, LinearLayout.LayoutParams(-1, dp(112)))
        previewCard.addView(text("预览随参数即时变化；外观滑杆目前仅作用于本应用预览。", 11f, muted, false))
        content.addView(previewCard)
        content.addView(space(14))

        val appearance = card()
        appearance.addView(text("外观调节", 16f, Color.WHITE, true))
        alphaLabel = text("", 13f, muted, false)
        appearance.addView(alphaLabel)
        appearance.addView(seek(0, 100, alpha) { alpha = it; save(); updatePreview() })
        radiusLabel = text("", 13f, muted, false)
        appearance.addView(radiusLabel)
        appearance.addView(seek(8, 40, radius) { radius = it; save(); updatePreview() })
        speedLabel = text("", 13f, muted, false)
        appearance.addView(speedLabel)
        appearance.addView(seek(25, 200, speed) { speed = it; speedLabel.text = "动画速度  ${speed}%"; save() })
        content.addView(appearance)
        content.addView(space(14))

        val features = card()
        features.addView(text("动态效果", 16f, Color.WHITE, true))
        features.addView(toggle("动态信息胶囊", "显示音乐、充电等状态的胶囊预览", capsuleEnabled) {
            capsuleEnabled = it; save(); updatePreview()
        })
        features.addView(toggle("液态玻璃高光", "开启边缘柔和高光效果", highlight) {
            highlight = it; save(); updatePreview()
        })
        features.addView(toggle("音乐状态", "预览音乐播放状态", true) { updatePreview() })
        features.addView(toggle("充电状态", "预览充电信息", true) { updatePreview() })
        content.addView(features)
        content.addView(space(14))

        val previewLaunch = card()\n        previewLaunch.addView(text("控制中心布局预览", 16f, Color.WHITE, true))\n        previewLaunch.addView(text("按照你提供的参考图制作的独立界面原型；本阶段按钮为视觉示意，尚未接管系统控制中心。", 12f, muted, false))\n        val openPreview = android.widget.Button(this).apply { text = "打开 Liquid Glass 控制中心" }\n        openPreview.setOnClickListener { startActivity(android.content.Intent(this, LiquidGlassControlCenterActivity::class.java)) }\n        previewLaunch.addView(openPreview)\n        content.addView(previewLaunch)\n        content.addView(space(14))\n\n        val note = card()
        note.addView(text("适配状态", 16f, Color.WHITE, true))
        note.addView(text("0.7.0 当前阶段先提供独立控制中心布局原型，快捷按钮及滑块尚未接入系统服务。现有充电胶囊和插件加载诊断逻辑保持不变。", 13f, muted, false))
        content.addView(note)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = rounded(panel, 22)
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean) =
        TextView(this).apply {
            text = value; textSize = size; setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(5), 0, dp(5))
        }

    private fun space(height: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(height))
    }

    private fun seek(min: Int, max: Int, value: Int, changed: (Int) -> Unit): SeekBar {
        val bar = SeekBar(this)
        bar.max = max - min
        bar.progress = (value - min).coerceIn(0, max - min)
        bar.progressTintList = ColorStateList.valueOf(accent)
        bar.thumbTintList = ColorStateList.valueOf(accent)
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) changed(progress + min)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        return bar
    }

    private fun toggle(title: String, subtitle: String, initial: Boolean, changed: (Boolean) -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(9), 0, dp(9))
        }
        val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(text(title, 14f, Color.WHITE, true))
        labels.addView(text(subtitle, 11f, muted, false))
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(Switch(this).apply {
            isChecked = initial
            setOnCheckedChangeListener { _: CompoundButton, checked: Boolean -> changed(checked) }
        })
        return row
    }

    private fun updatePreview() {
        if (!::previewCapsule.isInitialized) return
        previewCapsule.visibility = if (capsuleEnabled) View.VISIBLE else View.GONE
        val a = (alpha * 2.55f).toInt().coerceIn(0, 255)
        val shape = rounded(Color.argb(a, 170, 210, 245), radius)
        if (highlight) shape.setStroke(dp(1), Color.argb(150, 225, 245, 255))
        previewCapsule.background = shape
        previewCapsule.text = if (capsuleEnabled) "◉  音乐播放中     ⚡  充电 86%" else "动态胶囊已关闭"
        if (::alphaLabel.isInitialized) alphaLabel.text = "玻璃透明度  ${alpha}%"
        if (::radiusLabel.isInitialized) radiusLabel.text = "胶囊圆角  ${radius} dp"
        if (::speedLabel.isInitialized) speedLabel.text = "动画速度  ${speed}%"
    }

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radiusDp).toFloat()
    }

    private fun save() {
        prefs.edit().putInt("alpha", alpha).putInt("radius", radius).putInt("speed", speed)
            .putBoolean("highlight", highlight).putBoolean("capsule", capsuleEnabled).apply()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
