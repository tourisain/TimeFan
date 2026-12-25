package com.tourisain.timefan

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import android.widget.Toast
import com.tourisain.timefan.ui.AchievementDialog
import com.tourisain.timefan.ui.BackdropView
import com.tourisain.timefan.ui.GlassSource
import com.tourisain.timefan.ui.LiquidGlassButton
import com.tourisain.timefan.ui.LiquidGlassIconButton
import com.tourisain.timefan.ui.Palette
import com.tourisain.timefan.ui.PianoHallDialog
import com.tourisain.timefan.ui.SegmentedControl
import com.tourisain.timefan.ui.SettingsSheet
import com.tourisain.timefan.ui.TimerRingView
import com.tourisain.timefan.ui.Type
import com.tourisain.timefan.ui.dp
import com.tourisain.timefan.ui.textView
import kotlin.math.max
import kotlin.math.min

/**
 * The whole product: a wordmark, one mode line, one dial, one glass action.
 * Everything else was removed on purpose.
 */
class MainActivity : Activity(), TimerEngine.Listener {
    private lateinit var root: FrameLayout
    private lateinit var content: LinearLayout
    private lateinit var backdrop: BackdropView
    private lateinit var ring: TimerRingView
    private lateinit var segmented: SegmentedControl
    private lateinit var primary: LiquidGlassButton
    private lateinit var settingsButton: LiquidGlassIconButton

    private val palette: Palette = Palette.of(TimerMode.FOCUS, false)
    private var settingsSheet: SettingsSheet? = null
    private var achievementDialog: AchievementDialog? = null
    private var pianoHallDialog: PianoHallDialog? = null
    private val notificationRequestCode = 71
    private val audioImportRequestCode = 72
    private val notificationAskedKey = "notif_asked"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TimerEngine.init(this)
        setupWindow()
        buildInterface()
        setContentView(root)
        applySystemBarIcons()
        TimerEngine.addListener(this)
        updateUi(TimerEngine.state, force = true)
        if (TimerEngine.state.isRunning) TimerService.start(this)
    }

    override fun onResume() {
        super.onResume()
        TimerEngine.appVisible = true
        TimerEngine.ensureToday()
        TimerNotifications.cancelCompletion(this)
        if (TimerEngine.state.isRunning) TimerService.start(this)
        updateUi(TimerEngine.state, force = true)
        applyKeepScreenOn()
    }

    override fun onPause() {
        TimerEngine.appVisible = false
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onPause()
    }

    override fun onDestroy() {
        TimerEngine.removeListener(this)
        settingsSheet?.dismiss()
        achievementDialog?.dismiss()
        pianoHallDialog?.dismiss()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != audioImportRequestCode || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val imported = AmbientSound.importUri(uri)
        Toast.makeText(
            this,
            if (imported) "专注背景音已导入" else "无法读取该音频文件",
            Toast.LENGTH_SHORT,
        ).show()
        settingsSheet?.updateAmbient(AmbientSound.enabled, AmbientSound.displayName)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        moveTaskToBack(true)
    }

    override fun onTimerStateChanged(state: TimerState) {
        runOnUiThread {
            if (!isFinishing && !isDestroyed) updateUi(state, force = false)
        }
    }

    private fun setupWindow() {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    private fun applySystemBarIcons() {
        // The app is intentionally single-material lime white, so the icons are
        // always the dark ink variant, even when the system is in dark mode.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(mask, mask)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                window.decorView.systemUiVisibility or
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                    View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
    }

    private fun buildInterface() {
        val metrics = resources.displayMetrics
        val screenWidth = metrics.widthPixels
        val widthDp = screenWidth / metrics.density
        val heightDp = metrics.heightPixels / metrics.density
        val landscape = widthDp > heightDp
        val maxContentWidthDp = if (landscape) 840f else 520f
        val contentWidthDp = min(widthDp, maxContentWidthDp) - 56f
        val ringSizeDp = if (landscape) {
            minOf(330f, contentWidthDp / 2f - 28f, heightDp - 140f).coerceAtLeast(160f)
        } else {
            minOf(352f, contentWidthDp, heightDp - 290f).coerceAtLeast(190f)
        }

        root = FrameLayout(this)
        backdrop = BackdropView(this).apply { setPalette(palette) }
        root.addView(
            backdrop,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipToPadding = false
        }
        root.addView(
            content,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        // The glass buttons sample this exact paper scene, not a generic blur.
        val glassSource = GlassSource { canvas, left, top, width, height ->
            backdrop.renderCrop(canvas, left, top, width, height)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val wordmark = textView(this, "TimeFan", if (landscape) 23f else 25f, palette.text, 400).apply {
            typeface = Type.display(this@MainActivity)
            includeFontPadding = false
            letterSpacing = -0.025f
            gravity = Gravity.CENTER_VERTICAL
            defaultFocusHighlightEnabled = false
            contentDescription = "TimeFan，长按查看专注年轮"
            isLongClickable = true
            setOnLongClickListener {
                Haptics.tap(this)
                openAchievements()
                true
            }
        }
        header.addView(
            wordmark,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f),
        )
        settingsButton = LiquidGlassIconButton(this, glassSource).apply {
            setPalette(palette)
            setOnAction { openSettings() }
        }
        header.addView(settingsButton, LinearLayout.LayoutParams(dp(44f), dp(44f)))
        content.addView(
            header,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(if (landscape) 44f else 48f),
            ),
        )

        segmented = SegmentedControl(this, glassSource).apply {
            setPalette(palette)
            setMode(TimerEngine.state.mode)
            setOnSelectedListener { mode ->
                if (mode != TimerEngine.state.mode) TimerEngine.selectMode(mode)
            }
        }
        primary = LiquidGlassButton(this, glassSource).apply {
            setPalette(palette)
            setLabel("开始")
            setOnAction { onPrimaryAction() }
        }
        ring = TimerRingView(this).apply {
            setPalette(palette)
            isClickable = true
            setOnClickListener {
                Haptics.tap(this)
                onPrimaryAction()
            }
            setOnLongClickListener {
                Haptics.reset(this)
                TimerEngine.reset()
                true
            }
        }

        val primaryWidth = min(dp(232f), screenWidth - dp(84f))
        if (landscape) {
            val body = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            content.addView(
                body,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    0,
                    1f,
                ),
            )

            val controls = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, dp(24f), 0)
            }
            controls.addView(
                segmented,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(46f),
                ),
            )
            controls.addView(
                Space(this),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(28f)),
            )
            controls.addView(
                primary,
                LinearLayout.LayoutParams(primaryWidth, dp(58f)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                },
            )
            body.addView(
                controls,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f),
            )

            val dial = FrameLayout(this).apply {
                setPadding(dp(20f), 0, 0, 0)
            }
            dial.addView(
                ring,
                FrameLayout.LayoutParams(
                    dp(ringSizeDp),
                    dp(ringSizeDp),
                    Gravity.CENTER,
                ),
            )
            body.addView(
                dial,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f),
            )
        } else {
            content.addView(
                segmented,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(46f),
                ).apply { topMargin = dp(24f) },
            )

            content.addView(
                Space(this),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
            )

            content.addView(
                ring,
                LinearLayout.LayoutParams(dp(ringSizeDp), dp(ringSizeDp)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                },
            )

            content.addView(
                Space(this),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
            )

            content.addView(
                primary,
                LinearLayout.LayoutParams(primaryWidth, dp(58f)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                },
            )
            content.addView(
                Space(this),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10f)),
            )
        }

        root.setOnApplyWindowInsetsListener { _, insets ->
            val left: Int
            val top: Int
            val right: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                val cutout = insets.getInsets(WindowInsets.Type.displayCutout())
                left = max(bars.left, cutout.left)
                top = max(bars.top, cutout.top)
                right = max(bars.right, cutout.right)
                bottom = max(bars.bottom, cutout.bottom)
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
            val edge = if (screenWidth > dp(maxContentWidthDp + 56f)) {
                max(dp(28f), (screenWidth - dp(maxContentWidthDp)) / 2)
            } else {
                dp(28f)
            }
            content.setPadding(
                edge + left,
                top + dp(6f),
                edge + right,
                bottom + dp(12f),
            )
            insets
        }
    }

    private fun onPrimaryAction() {
        val state = TimerEngine.state
        if (state.phase == TimerPhase.RUNNING) {
            TimerEngine.pause()
            return
        }
        requestNotificationPermissionIfNeeded()
        TimerService.start(this)
        TimerEngine.start()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < 33) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) return
        val prefs = getPreferences(MODE_PRIVATE)
        if (prefs.getBoolean(notificationAskedKey, false)) return
        prefs.edit().putBoolean(notificationAskedKey, true).apply()
        requestPermissions(
            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
            notificationRequestCode,
        )
    }

    private fun openSettings() {
        if (settingsSheet?.isShowing == true) return
        val version = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull() ?: "1.0.0"
        val sheet = SettingsSheet(
            context = this,
            palette = palette,
            initial = TimerEngine.state.settings,
            versionName = version,
            ambientEnabled = AmbientSound.enabled,
            ambientName = AmbientSound.displayName,
            onAmbientEnabledChanged = { enabled -> AmbientSound.setEnabled(enabled) },
            onImportAmbient = { launchAudioPicker() },
            onSettingsChanged = { updated -> TimerEngine.updateSettings(updated) },
            onOpenAchievements = { openAchievements() },
            onOpenPianoHall = { openPianoHall() },
        )
        sheet.setOnDismissListener {
            settingsSheet = null
            if (!isFinishing && !isDestroyed) updateUi(TimerEngine.state, force = true)
        }
        settingsSheet = sheet
        sheet.show()
    }

    private fun openAchievements() {
        if (achievementDialog?.isShowing == true) return
        val dialog = AchievementDialog(this)
        dialog.setOnDismissListener { achievementDialog = null }
        achievementDialog = dialog
        dialog.show()
    }

    private fun openPianoHall() {
        if (pianoHallDialog?.isShowing == true) return
        val dialog = PianoHallDialog(this)
        dialog.setOnDismissListener { pianoHallDialog = null }
        pianoHallDialog = dialog
        dialog.show()
    }

    private fun launchAudioPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivityForResult(intent, audioImportRequestCode) }
            .onFailure {
                Toast.makeText(this, "系统文件选择器不可用", Toast.LENGTH_SHORT).show()
            }
    }

    private fun updateUi(state: TimerState, force: Boolean) {
        applyPalette()
        segmented.setMode(state.mode)
        ring.setState(state, palette)

        val label = when (state.phase) {
            TimerPhase.RUNNING -> "暂停"
            TimerPhase.PAUSED -> "继续"
            TimerPhase.IDLE -> "开始"
        }
        primary.setLabel(label)
        if (AchievementStore.consumePendingPulse()) {
            ring.revealMilestone()
        }
        applyKeepScreenOn()
    }

    private fun applyPalette() {
        backdrop.setPalette(palette)
        segmented.setPalette(palette)
        ring.setPalette(palette)
        primary.setPalette(palette)
        settingsButton.setPalette(palette)
    }

    private fun applyKeepScreenOn() {
        if (TimerEngine.state.isRunning) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}