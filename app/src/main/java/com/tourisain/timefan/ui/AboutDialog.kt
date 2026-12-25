package com.tourisain.timefan.ui

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.tourisain.timefan.Haptics
import kotlin.math.min

/** Editorial colophon: name, version, and the one address that matters. */
class AboutDialog(context: Context, private val versionName: String) : Dialog(context) {
    private val palette = Palette.of(com.tourisain.timefan.TimerMode.FOCUS, false)

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        val density = context.resources.displayMetrics.density
        val pad = (26 * density).toInt()
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(palette.glassSolid)
                cornerRadius = 28 * density
                setStroke((density).toInt().coerceAtLeast(1), 0x1F141412)
            }
            setPadding(pad, pad, pad, (24 * density).toInt())
        }

        val titleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleRow.addView(
            textView(context, "TimeFan", 32f, palette.text, 400).apply {
                typeface = Type.display(context)
                letterSpacing = -0.03f
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        val close = textView(context, "×", 26f, palette.text, 400).apply {
            gravity = Gravity.CENTER
            isClickable = true
            setPadding((8 * density).toInt(), 0, (4 * density).toInt(), 0)
            contentDescription = "关闭关于"
            setOnClickListener {
                Haptics.tap(this)
                dismiss()
            }
        }
        titleRow.addView(close)
        root.addView(titleRow)

        root.addView(
            textView(context, "A QUIET POMODORO", 9f, palette.textTertiary, 500).apply {
                letterSpacing = 0.24f
                setPadding(0, (2 * density).toInt(), 0, (22 * density).toInt())
            }
        )

        root.addView(
            line(context, 0x1A141412),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                bottomMargin = (18 * density).toInt()
            },
        )

        root.addView(labelValueRow("版本", versionName, showArrow = false))
        root.addView(
            labelValueRow("开发者", "tourisain@163.com", showArrow = true) { email ->
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard?.setPrimaryClip(ClipData.newPlainText("developer email", email))
                Toast.makeText(context, "邮箱已复制", Toast.LENGTH_SHORT).show()
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = (14 * density).toInt() },
        )

        setContentView(root)
        setCanceledOnTouchOutside(true)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.36f)
            val width = min(
                context.resources.displayMetrics.widthPixels - (52 * density).toInt(),
                (340 * density).toInt(),
            )
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
        }
    }

    private fun labelValueRow(
        label: String,
        value: String,
        showArrow: Boolean,
        onClick: ((String) -> Unit)? = null,
    ): LinearLayout {
        val density = context.resources.displayMetrics.density
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            if (onClick != null) {
                isClickable = true
                setOnClickListener {
                    Haptics.tap(this)
                    onClick(value)
                }
            }
        }
        row.addView(
            textView(context, label, 11f, palette.textSecondary, 400),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        row.addView(
            TextView(context).apply {
                text = value + if (showArrow) "  ↗" else ""
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setTextColor(palette.text)
                includeFontPadding = false
            }
        )
        return row
    }

    private fun line(context: Context, color: Int) = android.view.View(context).apply {
        setBackgroundColor(color)
    }
}