package com.statuslab.living

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = TextView(this).apply {
            text = "StatusLab 0.2.0\\n\\n架构骨架已安装。实际状态栏与液态玻璃功能尚未实现。\\n后续将按目标系统面板逐项适配。"
            textSize = 18f
            setPadding(40, 48, 40, 40)
        }
        setContentView(text)
    }
}
