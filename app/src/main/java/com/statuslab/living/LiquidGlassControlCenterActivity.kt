package com.statuslab.living

import android.app.Activity
import android.content.ClipData
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

/**
 * StatusLab Studio: functional local editor for the four persistent quick tiles.
 * It is intentionally isolated from SystemUI geometry and native panel hooks.
 */
class LiquidGlassControlCenterActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("statuslab_studio", MODE_PRIVATE) }
    private val white = Color.WHITE
    private val pale = 0xFFDCEBFA.toInt()
    private val muted = 0xFF9FB5D0.toInt()
    private val panel = 0x443D6792
    private val stroke = 0x88D9F5FF.toInt()
    private val allTiles = listOf(
        "flashlight" to "手电筒", "mute" to "静音", "airplane" to "飞行模式",
        "dnd" to "勿扰模式", "lock" to "锁屏", "rotation" to "方向锁定",
        "cast" to "投屏", "auto_brightness" to "自动亮度", "battery" to "省电模式",
        "screenshot" to "截图", "screen_record" to "屏幕录制", "hotspot" to "个人热点"
    )
    private var selected = mutableListOf("flashlight", "mute", "airplane", "dnd")
    private var order = mutableListOf<String>()
    private var page = 0
    private lateinit var body: LinearLayout
    private lateinit var title: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selected = readIds("selected", listOf("flashlight", "mute", "airplane", "dnd")).take(4).toMutableList()
        order = readIds("order", selected).filter { it in selected }.toMutableList()
        selected.forEach { if (it !in order) order.add(it) }
        page = intent.getIntExtra("studio_page", 0).coerceIn(0, 3)
        render()
    }

    private fun render() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(30), dp(16), dp(14))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF173F78.toInt(), 0xFF326EB4.toInt(), 0xFF7776B8.toInt())
            )
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label("STATUSLAB  ·  LIVING INTERFACE", 11f, 0xFFC6E8FF.toInt(), true))
            title = label("", 26f, white, true)
            addView(title)
            addView(label("快捷控制自定义工作台 · 设置保存在本机", 12f, pale))
        }
        root.addView(header)
        root.addView(space(14))
        val scroll = ScrollView(this).apply { isFillViewport = true }
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(space(10))
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = glassBackground(0x665D8FC4, 26)
            setPadding(dp(4), dp(5), dp(4), dp(5))
        }
        listOf("编辑", "排序", "主题", "设置").forEachIndexed { index, name ->
            val b = Button(this@LiquidGlassControlCenterActivity).apply {
                text = name
                textSize = 13f
                setTextColor(white)
                isAllCaps = false
                background = if (page == index) glassBackground(0xAA9CCFFF.toInt(), 20) else glassBackground(0x225FFFFF, 20)
                setOnClickListener { page = index; render() }
            }
            nav.addView(b, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                marginStart = dp(3); marginEnd = dp(3)
            })
        }
        root.addView(nav)
        setContentView(root)
        when (page) {
            0 -> buildEdit()
            1 -> buildSort()
            2 -> buildTheme()
            else -> buildSettings()
        }
    }

    private fun buildEdit() {
        title.text = "编辑快捷开关"
        addCard {
            addView(label("主界面固定显示 4 个位置", 17f, white, true))
            addView(label("勾选要常驻的功能。取消一个后即可选择其他功能，最多只能选择四个。", 12f, pale))
            addView(space(8))
            allTiles.forEach { (id, name) ->
                val check = CheckBox(this@LiquidGlassControlCenterActivity).apply {
                    text = name
                    textSize = 15f
                    setTextColor(white)
                    buttonTintList = android.content.res.ColorStateList.valueOf(0xFFBFE4FF.toInt())
                    isChecked = id in selected
                    setOnCheckedChangeListener { _, checked ->
                        if (checked && id !in selected && selected.size >= 4) {
                            isChecked = false
                            Toast.makeText(this@LiquidGlassControlCenterActivity, "主界面最多保留四个快捷开关", Toast.LENGTH_SHORT).show()
                        } else {
                            if (checked && id !in selected) selected.add(id)
                            if (!checked) selected.remove(id)
                            order = order.filter { it in selected }.toMutableList()
                            selected.forEach { if (it !in order) order.add(it) }
                            persist()
                        }
                    }
                }
                addView(check)
            }
        }
        addCard {
            addView(label("当前主界面预览", 16f, white, true))
            addView(tilePreview())
            addView(label("保存后，控制中心快捷区域仍保持 2×2 四格布局。", 11f, pale))
        }
    }

    private fun buildSort() {
        title.text = "拖动调整顺序"
        addCard {
            addView(label("长按卡片并拖到目标位置", 17f, white, true))
            addView(label("拖动结束后自动保存。这里的顺序就是主界面 2×2 的显示顺序。", 12f, pale))
            addView(space(10))
            val list = LinearLayout(this@LiquidGlassControlCenterActivity).apply { orientation = LinearLayout.VERTICAL }
            fun rebuild() {
                list.removeAllViews()
                order.filter { it in selected }.forEachIndexed { index, id ->
                    val name = allTiles.firstOrNull { it.first == id }?.second ?: id
                    val item = LinearLayout(this@LiquidGlassControlCenterActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(14), dp(12), dp(14), dp(12))
                        background = glassBackground(0x665C83B5, 18)
                        tag = id
                        addView(label("☰", 22f, white, true))
                        addView(label("  ${index + 1}.  $name", 16f, white, true), LinearLayout.LayoutParams(0, -2, 1f))
                        addView(label("长按拖动", 11f, pale))
                    }
                    item.setOnLongClickListener { view ->
                        val clip = ClipData.newPlainText("statuslab_tile", id)
                        view.startDragAndDrop(clip, View.DragShadowBuilder(view), id, 0)
                    }
                    item.setOnDragListener { target, event ->
                        if (event.action == DragEvent.ACTION_DROP) {
                            val dragged = event.localState as? String
                            val targetId = target.tag as? String
                            if (dragged != null && targetId != null && dragged != targetId) {
                                val from = order.indexOf(dragged)
                                val to = order.indexOf(targetId)
                                if (from >= 0 && to >= 0) {
                                    val moved = order.removeAt(from)
                                    order.add(to, moved)
                                    persist()
                                    rebuild()
                                }
                            }
                            true
                        } else event.action == DragEvent.ACTION_DRAG_STARTED || event.action == DragEvent.ACTION_DRAG_ENTERED ||
                            event.action == DragEvent.ACTION_DRAG_LOCATION || event.action == DragEvent.ACTION_DRAG_EXITED
                    }
                    list.addView(item, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                }
            }
            rebuild()
            addView(list)
        }
    }

    private fun buildTheme() {
        title.text = "液态玻璃主题"
        addCard {
            addView(label("材质与色彩", 17f, white, true))
            addView(label("透明度  ${prefs.getInt("glass_alpha", 72)}%", 13f, pale))
            addView(slider(0, 100, prefs.getInt("glass_alpha", 72)) {
                prefs.edit().putInt("glass_alpha", it).apply()
                render()
            })
            addView(label("圆角  ${prefs.getInt("glass_radius", 24)} dp", 13f, pale))
            addView(slider(12, 36, prefs.getInt("glass_radius", 24)) {
                prefs.edit().putInt("glass_radius", it).apply()
                render()
            })
            addView(label("主题色", 14f, white, true))
            val colors = listOf("冰川蓝" to 0xFF65B9FF.toInt(), "极光紫" to 0xFFB49AFF.toInt(), "薄荷青" to 0xFF62E0C0.toInt())
            colors.forEach { (name, color) ->
                val b = Button(this@LiquidGlassControlCenterActivity).apply {
                    text = "●  $name"
                    setTextColor(color)
                    isAllCaps = false
                    background = glassBackground(0x445D83B5, 16)
                    setOnClickListener { prefs.edit().putInt("theme_color", color).apply(); Toast.makeText(this@LiquidGlassControlCenterActivity, "$name 已保存", Toast.LENGTH_SHORT).show() }
                }
                addView(b, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(6) })
            }
            addView(label("以上参数先保存为 StatusLab 主题配置；不会直接改写 MIUI 原生控制中心尺寸。", 11f, pale))
        }
    }

    private fun buildSettings() {
        title.text = "StatusLab 设置"
        addCard {
            addView(label("快捷区域行为", 17f, white, true))
            settingRow("固定四个快捷位置", "主界面始终保持 2×2 四格", "fixed_four", true)
            settingRow("长按进入排序", "在排序页长按卡片开始拖动", "long_drag", true)
            settingRow("保存后立即应用预览", "修改后同步更新本地预览配置", "live_preview", true)
            settingRow("触感反馈", "拖动和选择时提供轻微反馈", "haptics", true)
        }
        addCard {
            addView(label("说明", 16f, white, true))
            addView(label("此版本实现的是 StatusLab 应用内的编辑、排序、主题和设置页面。系统快捷开关的真实执行、以及将配置注入 MIUI 控制中心，仍需单独适配并在目标手机验证。", 12f, pale))
        }
    }

    private fun settingRow(name: String, desc: String, key: String, default: Boolean) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
        val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        line.addView(label(name, 14f, white, true), LinearLayout.LayoutParams(0, -2, 1f))
        val check = android.widget.Switch(this).apply {
            isChecked = prefs.getBoolean(key, default)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() }
        }
        line.addView(check)
        row.addView(line)
        row.addView(label(desc, 11f, pale))
        body.addView(row)
    }

    private fun tilePreview(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        for (r in 0..1) {
            val line = LinearLayout(this@LiquidGlassControlCenterActivity).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in 0..1) {
                val index = r * 2 + c
                val id = order.filter { it in selected }.getOrNull(index)
                val name = allTiles.firstOrNull { it.first == id }?.second ?: "未选择"
                val cell = label(name, 14f, white, true).apply {
                    gravity = Gravity.CENTER
                    background = glassBackground(0x665C83B5, 18)
                }
                line.addView(cell, LinearLayout.LayoutParams(0, dp(76), 1f).apply {
                    marginEnd = dp(6); bottomMargin = dp(6)
                })
            }
            addView(line)
        }
    }

    private fun addCard(block: LinearLayout.() -> Unit) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = glassBackground(panel, 24)
            block()
        }
        body.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
    }

    private fun slider(min: Int, max: Int, value: Int, changed: (Int) -> Unit): SeekBar {
        val seek = SeekBar(this).apply {
            this.max = max - min
            progress = (value - min).coerceIn(0, max - min)
            progressTintList = android.content.res.ColorStateList.valueOf(0xFFBFE4FF.toInt())
            thumbTintList = android.content.res.ColorStateList.valueOf(white)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) changed(p + min) }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        }
        return seek
    }

    private fun readIds(key: String, fallback: List<String>): List<String> {
        val raw = prefs.getString(key, null) ?: return fallback
        return raw.split(",").filter { it.isNotBlank() && allTiles.any { tile -> tile.first == it } }
    }

    private fun persist() {
        prefs.edit().putString("selected", selected.joinToString(","))
            .putString("order", order.joinToString(",")).apply()
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(5), 0, dp(5))
        }

    private fun space(height: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(height))
    }

    private fun glassBackground(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), stroke)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
