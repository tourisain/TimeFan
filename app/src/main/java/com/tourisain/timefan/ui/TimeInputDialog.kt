package com.tourisain.timefan.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.tourisain.timefan.Haptics
import kotlin.math.min

/** Small ink-on-paper number sheet used for arbitrary duration values. */
class TimeInputDialog(
    context: Context,
    private val title: String,
    initial: Int,
    private val minValue: Int,
    private val maxValue: Int,
    private val onConfirm: (Int) -> Unit,
) : Dialog(context) {
    private val palette = Palette.of(com.tourisain.timefan.TimerMode.FOCUS, false)

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        val density = context.resources.displayMetrics.density
        val pad = (24 * density).toInt()
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(palette.glassSolid)
                cornerRadius = 26 * density
                setStroke((density).toInt().coerceAtLeast(1), 0x1F141412)
            }
            setPadding(pad, pad, pad, (18 * density).toInt())
        }

        root.addView(
            textView(context, title, 17f, palette.text, 500),
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )
        root.addView(
            textView(context, "$minValue – $maxValue 分钟", 11f, palette.textTertiary, 400).apply {
                setPadding(0, (5 * density).toInt(), 0, (20 * density).toInt())
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )

        val input = EditText(context).apply {
            setText(initial.toString())
            setSelectAllOnFocus(true)
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(3))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 42f)
            setTextColor(palette.text)
            typeface = Type.numerals(context)
            includeFontPadding = false
            gravity = Gravity.CENTER
            background = null
            imeOptions = EditorInfo.IME_ACTION_DONE
            setPadding(0, 0, 0, (10 * density).toInt())
        }
        root.addView(
            input,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                input.text.toString().toIntOrNull()?.let {
                    onConfirm(it.coerceIn(minValue, maxValue))
                }
                dismiss()
                true
            } else {
                false
            }
        }
        root.addView(
            android.view.View(context).apply {
                setBackgroundColor(0x26141412)
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1),
        )

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, (16 * density).toInt(), 0, 0)
        }
        val cancel = textView(context, "取消", 14f, palette.textSecondary, 400).apply {
            gravity = Gravity.CENTER
            isClickable = true
            setPadding((16 * density).toInt(), (10 * density).toInt(), (16 * density).toInt(), (10 * density).toInt())
            setOnClickListener {
                Haptics.tap(this)
                dismiss()
            }
        }
        val confirm = textView(context, "确定", 14f, palette.text, 500).apply {
            gravity = Gravity.CENTER
            isClickable = true
            setPadding((16 * density).toInt(), (10 * density).toInt(), (16 * density).toInt(), (10 * density).toInt())
            setOnClickListener {
                Haptics.tap(this)
                val parsed = input.text.toString().toIntOrNull()
                if (parsed != null) {
                    onConfirm(parsed.coerceIn(minValue, maxValue))
                }
                dismiss()
            }
        }
        actions.addView(cancel)
        actions.addView(confirm)
        root.addView(actions)

        setContentView(root)
        setCanceledOnTouchOutside(true)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.34f)
            val width = min(
                context.resources.displayMetrics.widthPixels - (48 * density).toInt(),
                (330 * density).toInt(),
            )
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        }
        setOnShowListener {
            input.requestFocus()
            input.setSelection(input.text.length)
            window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        }
    }
}