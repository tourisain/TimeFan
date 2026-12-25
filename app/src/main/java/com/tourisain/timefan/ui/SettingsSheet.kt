package com.tourisain.timefan.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.tourisain.timefan.Haptics
import com.tourisain.timefan.TimerSettings
import kotlin.math.min

/**
 * The only secondary surface: durations, three preferences, focus audio, and a
 * colophon. No drag handle, no scrollbar, no save button.
 */
class SettingsSheet(
    context: Context,
    private val palette: Palette,
    initial: TimerSettings,
    private val versionName: String,
    private var ambientEnabled: Boolean,
    private var ambientName: String?,
    private val onAmbientEnabledChanged: (Boolean) -> Unit,
    private val onImportAmbient: () -> Unit,
    private val onSettingsChanged: (TimerSettings) -> Unit,
    private val onOpenAchievements: () -> Unit,
    private val onOpenPianoHall: () -> Unit,
) : Dialog(context) {
    private var current = initial
    private lateinit var root: LinearLayout
    private var dismissing = false
    private var updatingAmbient = false
    private var ambientSwitch: IosSwitch? = null
    private var ambientImport: TextView? = null

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        val screenH = context.resources.displayMetrics.heightPixels
        val sheetHeight = min(context.dp(640f), (screenH * 0.86f).toInt())
        root = buildContent()
        setContentView(root)
        setCanceledOnTouchOutside(true)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.32f)
            setLayout(
                min(context.resources.displayMetrics.widthPixels, context.dp(540f)),
                sheetHeight,
            )
            setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                setStatusBarColor(Color.TRANSPARENT)
                setNavigationBarColor(Color.TRANSPARENT)
            }
        }
        setOnShowListener {
            root.post {
                root.translationY = root.height.toFloat()
                root.alpha = 0.7f
                root.animate().translationY(0f).alpha(1f).setDuration(320L).start()
            }
        }
    }

    override fun dismiss() {
        if (dismissing) return
        dismissing = true
        root.animate()
            .translationY(root.height.toFloat())
            .alpha(0.8f)
            .setDuration(220L)
            .withEndAction { super.dismiss() }
            .start()
    }

    override fun onBackPressed() {
        dismiss()
    }

    /** Refresh after the system audio picker returns while this sheet is open. */
    fun updateAmbient(enabled: Boolean, name: String?) {
        ambientEnabled = enabled
        ambientName = name
        ambientImport?.text = if (name != null) "更换" else "导入"
        val toggle = ambientSwitch ?: return
        updatingAmbient = true
        toggle.isEnabled = name != null
        toggle.alpha = if (name != null) 1f else 0.35f
        toggle.setChecked(enabled && name != null, true)
        updatingAmbient = false
    }

    private fun buildContent(): LinearLayout {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(palette.glassSolid)
                cornerRadii = floatArrayOf(
                    context.dp(30f).toFloat(), context.dp(30f).toFloat(),
                    context.dp(30f).toFloat(), context.dp(30f).toFloat(),
                    0f, 0f, 0f, 0f,
                )
            }
            setPadding(context.dp(24f), context.dp(12f), context.dp(24f), context.dp(14f))
        }
        container.setOnApplyWindowInsetsListener { view, insets ->
            val bottom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets.getInsets(WindowInsets.Type.navigationBars()).bottom
            } else {
                @Suppress("DEPRECATION")
                insets.systemWindowInsetBottom
            }
            view.setPadding(
                context.dp(24f),
                context.dp(12f),
                context.dp(24f),
                context.dp(14f) + bottom,
            )
            insets
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                context.dp(66f),
            )
        }
        header.addView(
            textView(context, "设置", 25f, palette.text, 500),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        val close = textView(context, "×", 27f, palette.text, 400).apply {
            gravity = Gravity.CENTER
            includeFontPadding = false
            isClickable = true
            isFocusable = true
            contentDescription = "关闭设置"
            setOnClickListener {
                Haptics.tap(this)
                dismiss()
            }
        }
        header.addView(close, LinearLayout.LayoutParams(context.dp(44f), context.dp(44f)))
        container.addView(header)

        val scroll = ScrollView(context).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
        }
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, context.dp(4f))
        }
        scroll.addView(
            body,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )
        container.addView(scroll)

        body.addView(sectionLabel("计时"))
        body.addView(
            durationRow(
                "专注",
                current.focusMinutes,
                listOf(15, 25, 45, 50),
                "分钟",
                minValue = 1,
                maxValue = 180,
            ) {
                current = current.copy(focusMinutes = it)
                onSettingsChanged(current)
            }
        )
        body.addView(divider())
        body.addView(
            durationRow(
                "短休息",
                current.shortBreakMinutes,
                listOf(5, 10, 15, 20),
                "分钟",
                minValue = 1,
                maxValue = 60,
            ) {
                current = current.copy(shortBreakMinutes = it)
                onSettingsChanged(current)
            }
        )
        body.addView(divider())
        body.addView(
            durationRow(
                "长休息",
                current.longBreakMinutes,
                listOf(15, 20, 25, 30),
                "分钟",
                minValue = 1,
                maxValue = 120,
            ) {
                current = current.copy(longBreakMinutes = it)
                onSettingsChanged(current)
            }
        )

        body.addView(sectionLabel("偏好").apply { setPadding(0, context.dp(22f), 0, 0) })
        body.addView(
            switchRow("自动开始下一段", current.autoStart) {
                current = current.copy(autoStart = it)
                onSettingsChanged(current)
            }
        )
        body.addView(divider())
        body.addView(
            switchRow("完成提示音", current.sound) {
                current = current.copy(sound = it)
                onSettingsChanged(current)
            }
        )
        body.addView(divider())
        body.addView(
            switchRow("触感反馈", current.haptics) {
                current = current.copy(haptics = it)
                onSettingsChanged(current)
            }
        )

        body.addView(sectionLabel("音效").apply { setPadding(0, context.dp(22f), 0, 0) })
        body.addView(ambientRow())

        val links = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, context.dp(2f), 0, 0)
        }
        links.addView(
            textLink("专注年轮") {
                dismiss()
                onOpenAchievements()
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                context.dp(44f),
            ),
        )
        links.addView(
            textLink("关于 TimeFan") {
                AboutDialog(context, versionName).show()
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                context.dp(44f),
            ),
        )
        container.addView(
            links,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )

        return container
    }

    private fun sectionLabel(text: String): TextView =
        textView(context, text, 10f, palette.textTertiary, 500).apply {
            letterSpacing = 0.18f
            setPadding(0, context.dp(14f), 0, context.dp(8f))
        }

    private fun divider(): View = View(context).apply {
        background = ColorDrawable(palette.divider)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            1,
        ).apply { topMargin = context.dp(5f); bottomMargin = context.dp(5f) }
    }

    private fun durationRow(
        title: String,
        initial: Int,
        presets: List<Int>,
        suffix: String,
        minValue: Int,
        maxValue: Int,
        onChange: (Int) -> Unit,
    ): LinearLayout {
        var value = initial
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, context.dp(10f), 0, context.dp(4f))
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(
            textView(context, title, 15f, palette.text, 500),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        val valueLabel = textView(context, "$value $suffix", 11.5f, palette.textSecondary, 400)
        header.addView(valueLabel)
        wrapper.addView(header)

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, context.dp(10f), 0, 0)
        }
        val choices = mutableListOf<TextView>()
        for (preset in presets) {
            val choice = TextView(context).apply {
                text = preset.toString()
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                includeFontPadding = false
                isClickable = true
                contentDescription = "$title $preset $suffix"
                setOnClickListener {
                    Haptics.tap(this)
                    value = preset
                    refreshChoices(choices, presets, value, suffix, valueLabel)
                    onChange(value)
                }
            }
            choices.add(choice)
            row.addView(
                choice,
                LinearLayout.LayoutParams(0, context.dp(36f), 1f),
            )
        }
        val custom = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            includeFontPadding = false
            isClickable = true
            contentDescription = "自定义$title"
            setOnClickListener {
                Haptics.tap(this)
                TimeInputDialog(
                    context,
                    "自定义$title",
                    value,
                    minValue,
                    maxValue,
                ) { newValue ->
                    value = newValue
                    refreshChoices(choices, presets, value, suffix, valueLabel)
                    onChange(value)
                }.show()
            }
        }
        choices.add(custom)
        row.addView(custom, LinearLayout.LayoutParams(0, context.dp(36f), 1.2f))
        refreshChoices(choices, presets, value, suffix, valueLabel)
        wrapper.addView(row)
        return wrapper
    }

    private fun refreshChoices(
        choices: List<TextView>,
        presets: List<Int>,
        value: Int,
        suffix: String,
        valueLabel: TextView,
    ) {
        valueLabel.text = "$value $suffix"
        for (i in presets.indices) {
            val active = presets[i] == value
            styleChoice(choices[i], active, presets[i].toString())
        }
        val customActive = value !in presets
        val custom = choices.last()
        styleChoice(custom, customActive, if (customActive) value.toString() else "自定义")
    }

    private fun styleChoice(choice: TextView, active: Boolean, label: String) {
        choice.text = label
        choice.setTextColor(if (active) palette.text else palette.textTertiary)
        choice.typeface = Type.weight(if (active) 500 else 400)
        choice.isSelected = active
    }

    private fun ambientRow(): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, context.dp(14f), 0, context.dp(14f))
        }
        row.addView(
            textView(context, "专注背景音", 15f, palette.text, 500),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )

        val import = textView(
            context,
            if (ambientName != null) "更换" else "导入",
            12f,
            palette.text,
            500,
        ).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.06f
            isClickable = true
            isFocusable = true
            contentDescription = "导入专注背景音"
            setPadding(context.dp(8f), context.dp(8f), context.dp(12f), context.dp(8f))
            setOnClickListener {
                Haptics.tap(this)
                onImportAmbient()
            }
        }
        val hall = textView(context, "曲库", 12f, palette.text, 500).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.06f
            isClickable = true
            isFocusable = true
            defaultFocusHighlightEnabled = false
            contentDescription = "打开钢琴厅"
            setPadding(context.dp(8f), context.dp(8f), context.dp(10f), context.dp(8f))
            setOnClickListener {
                Haptics.tap(this)
                dismiss()
                onOpenPianoHall()
            }
        }
        row.addView(hall)
        ambientImport = import
        row.addView(import)

        val toggle = IosSwitch(context).apply {
            setPalette(palette)
            contentDescription = "专注背景音"
            isEnabled = ambientName != null
            alpha = if (ambientName != null) 1f else 0.35f
            setChecked(ambientEnabled && ambientName != null, false)
            setOnCheckedChangeListener { checked ->
                if (!updatingAmbient) {
                    ambientEnabled = checked
                    onAmbientEnabledChanged(checked)
                }
            }
        }
        ambientSwitch = toggle
        row.addView(toggle, LinearLayout.LayoutParams(context.dp(51f), context.dp(31f)))
        return row
    }

    private fun switchRow(
        title: String,
        initial: Boolean,
        onChange: (Boolean) -> Unit,
    ): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, context.dp(14f), 0, context.dp(14f))
        }
        row.addView(
            textView(context, title, 15f, palette.text, 500),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        val toggle = IosSwitch(context).apply {
            setPalette(palette)
            contentDescription = title
            setChecked(initial, false)
            setOnCheckedChangeListener(onChange)
        }
        row.addView(toggle, LinearLayout.LayoutParams(context.dp(51f), context.dp(31f)))
        return row
    }

    private fun textLink(label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(palette.text)
            typeface = Type.weight(500)
            includeFontPadding = false
            letterSpacing = 0.08f
            isClickable = true
            isFocusable = true
            defaultFocusHighlightEnabled = false
            contentDescription = label
            setOnClickListener {
                Haptics.tap(this)
                onClick()
            }
        }
    }
}