package com.tourisain.timefan.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import com.tourisain.timefan.AchievementStore
import com.tourisain.timefan.Haptics
import com.tourisain.timefan.Milestone
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale
import kotlin.math.min

/**
 * The quiet archive: one year ring, one line for this week, and six seals.
 * No section labels, dividers, card chrome, quotes or locked-state descriptions.
 */
class AchievementDialog(context: Context) : Dialog(context) {
    private val palette = Palette.of(com.tourisain.timefan.TimerMode.FOCUS, false)
    private val dateFormat = SimpleDateFormat("MM.dd", Locale.US)

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        val year = LocalDate.now().year
        val summary = AchievementStore.yearSummary(year)
        val week = AchievementStore.weekSummary()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.bgTop)
            setPadding(context.dp(28f), 0, context.dp(28f), 0)
        }
        root.setOnApplyWindowInsetsListener { view, insets ->
            val left: Int
            val top: Int
            val right: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                val cutout = insets.getInsets(WindowInsets.Type.displayCutout())
                left = maxOf(bars.left, cutout.left)
                top = maxOf(bars.top, cutout.top)
                right = maxOf(bars.right, cutout.right)
                bottom = maxOf(bars.bottom, cutout.bottom)
            } else {
                @Suppress("DEPRECATION")
                left = insets.systemWindowInsetLeft
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                right = insets.systemWindowInsetRight
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
            }
            view.setPadding(
                context.dp(28f) + left,
                top + context.dp(8f),
                context.dp(28f) + right,
                bottom + context.dp(16f),
            )
            insets
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(
            textView(context, "专注年轮", 24f, palette.text, 500),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        val close = textView(context, "×", 27f, palette.text, 400).apply {
            gravity = Gravity.CENTER
            includeFontPadding = false
            isClickable = true
            defaultFocusHighlightEnabled = false
            contentDescription = "关闭专注年轮"
            setOnClickListener {
                Haptics.tap(this)
                dismiss()
            }
        }
        header.addView(close, LinearLayout.LayoutParams(context.dp(44f), context.dp(44f)))
        root.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(50f)))

        val scroll = ScrollView(context).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
        }
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, context.dp(2f), 0, context.dp(18f))
        }
        scroll.addView(
            body,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )
        root.addView(
            scroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
        )

        val ringSize = min(context.resources.displayMetrics.widthPixels - context.dp(86f), context.dp(330f))
        val ring = YearRingView(context).apply {
            setPalette(palette)
            setData(year, AchievementStore.daysForYear(year), summary)
        }
        body.addView(
            ring,
            LinearLayout.LayoutParams(ringSize, ringSize).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            },
        )

        body.addView(
            textView(
                context,
                "本周 ${shortDuration(week.seconds)}  ·  ${week.sessions} 个  ·  连续 ${week.streak} 天",
                10.5f,
                palette.textSecondary,
                400,
            ).apply {
                gravity = Gravity.CENTER
                letterSpacing = 0.03f
                setPadding(0, context.dp(6f), 0, 0)
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )

        val grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, context.dp(24f), 0, 0)
        }
        val milestones = AchievementStore.milestones
        for (row in 0 until 2) {
            val rowView = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            for (col in 0 until 3) {
                val index = row * 3 + col
                val cell = if (index < milestones.size) milestoneCell(milestones[index]) else Space(context)
                rowView.addView(
                    cell,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
            }
            grid.addView(
                rowView,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { if (row == 0) bottomMargin = context.dp(20f) },
            )
        }
        body.addView(
            grid,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )

        setContentView(root)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(palette.bgTop))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setGravity(Gravity.CENTER)
            setDimAmount(0f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                setStatusBarColor(Color.TRANSPARENT)
                setNavigationBarColor(Color.TRANSPARENT)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window?.insetsController?.setSystemBarsAppearance(mask, mask)
        } else {
            @Suppress("DEPRECATION")
            window?.decorView?.systemUiVisibility =
                (window?.decorView?.systemUiVisibility ?: 0) or
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                    View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        setOnShowListener {
            root.alpha = 0f
            root.translationY = context.dp(10f).toFloat()
            root.animate().alpha(1f).translationY(0f).setDuration(320L).start()
        }
    }

    private fun milestoneCell(milestone: Milestone): LinearLayout {
        val unlockedAt = AchievementStore.unlockedAt(milestone.id)
        val cell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(context.dp(4f), 0, context.dp(4f), 0)
        }
        cell.addView(
            SealView(
                context,
                character = milestone.seal,
                unlocked = unlockedAt != null,
                palette = palette,
            ),
            LinearLayout.LayoutParams(context.dp(38f), context.dp(38f)),
        )
        cell.addView(
            textView(
                context,
                milestone.title,
                10.5f,
                if (unlockedAt != null) palette.text else palette.textSecondary,
                500,
            ).apply {
                gravity = Gravity.CENTER
                setPadding(0, context.dp(6f), 0, 0)
            }
        )
        if (unlockedAt != null) {
            cell.addView(
                textView(context, dateFormat.format(Date(unlockedAt)), 8.5f, palette.textTertiary, 400).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, context.dp(3f), 0, 0)
                }
            )
        }
        return cell
    }

    private fun shortDuration(seconds: Long): String {
        if (seconds < 60) return "0m"
        val minutes = seconds / 60
        return if (minutes < 60) "${minutes}m" else "${minutes / 60}h${minutes % 60}m"
    }

    private class SealView(
        context: Context,
        private val character: String,
        private val unlocked: Boolean,
        private val palette: Palette,
    ) : View(context) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val radius = min(width, height) / 2f
            fill.color = if (unlocked) palette.text else 0x10141412
            canvas.drawCircle(cx, cy, radius, fill)
            text.color = if (unlocked) palette.bgTop else palette.textTertiary
            text.textSize = width * 0.42f
            val baseline = cy - (text.ascent() + text.descent()) / 2f
            canvas.drawText(character, cx, baseline, text)
        }
    }
}
