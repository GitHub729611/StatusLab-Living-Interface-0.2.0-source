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
import android.widget.TextView

/** Standalone visual prototype. Controls are intentionally demo-only in this stage. */
class LiquidGlassControlCenterActivity : Activity() {
    private val white = Color.WHITE
    private val pale = 0xDDF3FAFF.toInt()
    private val glass = 0x553D7896
    private val stroke = 0x88D9F5FF.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = 0xDD071A2A.toInt()
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(34), dp(14), dp(16))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF087BB0.toInt(), 0xFF176D91.toInt(), 0xFFB08C46.toInt(), 0xFF075B72.toInt())
            )
        }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(page)
        page.addView(row(text("12:14   ◇  ▷  ◉", 13f, white), text("VPN   ▰  ◉", 12f, white), -1))
        page.addView(space(18))
        page.addView(glassCard().apply {
            addView(text("✕                                           ⋮       Share", 19f, white))
            addView(space(14))
            val top = row(
                glassCard().apply {
                    addView(text("✈       ◉", 27f, white))
                    addView(space(16))
                    addView(text("      Wi-Fi     ᛒ", 22f, white))
                    addView(text("   Cellular     VPN", 12f, pale))
                },
                glassCard().apply {
                    addView(text("◉             ♟", 27f, white))
                    addView(space(16))
                    addView(text("☾  Do Not Disturb", 16f, white))
                }, 0
            )
            addView(top)
        })
        page.addView(space(12))
        val mediaRow = row(
            glassCard().apply {
                gravity = Gravity.CENTER
                addView(text("🔊", 28f, white))
                addView(space(8))
                addView(text("VOLUME", 9f, pale))
            },
            glassCard().apply {
                addView(text("♫   NOW PLAYING", 12f, pale))
                addView(space(8))
                addView(text("BIG TIME  ·  Wizkid", 17f, white, true))
                addView(text("━━━━━━━━━━━━━━━━━━━━", 15f, 0xFFEAF8FF.toInt()))
                addView(text("◀             ▶             ▶", 23f, white))
                addView(text("1:20                                      -0:29", 10f, pale))
            }, 0
        )
        page.addView(mediaRow)
        page.addView(space(12))
        page.addView(glassCard().apply {
            addView(text("☼     ━━━━━━━━━━━━━━━━━━━━━━━", 23f, white))
            addView(text("BRIGHTNESS", 9f, pale))
        })
        page.addView(space(12))
        val actions = listOf(
            listOf("▤" to "Flashlight", "▦" to "Calculator", "◎" to "Music ID", "▱" to "Battery"),
            listOf("▣" to "Cast", "◷" to "Timer", "◉" to "Record", " " to ""),
            listOf("✳" to "Assistant", "∿" to "Sound", "▦" to "QR Scan", "♧" to "Hearing")
        )
        actions.forEach { line ->
            page.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                line.forEach { (symbol, label) ->
                    addView(glassCard().apply {
                        gravity = Gravity.CENTER
                        addView(text(symbol, 27f, white))
                        addView(text(label, 9f, pale))
                    }, LinearLayout.LayoutParams(0, dp(88), 1f).apply { marginEnd = dp(6) })
                }
            })
            page.addView(space(8))
        }
        page.addView(text("STATUSLAB  ·  LIQUID GLASS  ·  布局预览版", 10f, pale).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(10))
        })
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun glassCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = GradientDrawable().apply {
            setColor(glass)
            cornerRadius = dp(25).toFloat()
            setStroke(dp(1), stroke)
        }
    }
    private fun row(a: View, b: View, ignored: Int): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(a, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(7) })
            addView(b, LinearLayout.LayoutParams(0, -2, 1f))
        }
    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = s; textSize = size; setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
        }
    private fun space(h: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(h)) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
