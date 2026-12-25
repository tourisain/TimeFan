package com.tourisain.timefan.ui

import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.widget.BaseAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.tourisain.timefan.AmbientSound
import com.tourisain.timefan.Haptics
import com.tourisain.timefan.PianoCatalog
import com.tourisain.timefan.PianoTrack
import java.util.Locale

/**
 * The public-domain piano hall. Tapping a row selects it for focus and starts a
 * preview; long-pressing exposes source and license information.
 */
class PianoHallDialog(context: Context) : Dialog(context) {
    private val palette = Palette.of(com.tourisain.timefan.TimerMode.FOCUS, false)
    private var previewPlayer: MediaPlayer? = null
    private var previewId: String? = null
    private lateinit var adapter: TrackAdapter
    private var selectedId: String? = AmbientSound.selectedTrackId

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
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
                top + context.dp(10f),
                context.dp(28f) + right,
                bottom + context.dp(14f),
            )
            insets
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titles = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(textView(context, "钢琴厅", 24f, palette.text, 500))
        titles.addView(
            textView(context, "${PianoCatalog.tracks.size} 首公版钢琴录音", 9.5f, palette.textTertiary, 400).apply {
                letterSpacing = 0.08f
                setPadding(0, context.dp(3f), 0, 0)
            },
        )
        header.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val close = textView(context, "×", 27f, palette.text, 400).apply {
            gravity = Gravity.CENTER
            includeFontPadding = false
            isClickable = true
            defaultFocusHighlightEnabled = false
            contentDescription = "关闭钢琴厅"
            setOnClickListener {
                Haptics.tap(this)
                dismiss()
            }
        }
        header.addView(close, LinearLayout.LayoutParams(context.dp(44f), context.dp(44f)))
        root.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(52f)))

        val list = ListView(context).apply {
            divider = ColorDrawable(0x0E141412)
            dividerHeight = 1
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setBackgroundColor(palette.bgTop)
            cacheColorHint = Color.TRANSPARENT
        }
        adapter = TrackAdapter()
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            if (position in PianoCatalog.tracks.indices) select(PianoCatalog.tracks[position])
        }
        list.setOnItemLongClickListener { _, _, position, _ ->
            if (position in PianoCatalog.tracks.indices) showInfo(PianoCatalog.tracks[position])
            true
        }
        val footer = textView(
            context,
            "录音来自 Wikimedia Commons · 长按曲目查看来源与许可",
            9f,
            palette.textTertiary,
            400,
        ).apply {
            gravity = Gravity.CENTER
            setPadding(0, context.dp(18f), 0, context.dp(14f))
        }
        list.addFooterView(footer, null, false)
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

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
            AmbientSound.suspendForPreview()
            root.alpha = 0f
            root.translationY = context.dp(10f).toFloat()
            root.animate().alpha(1f).translationY(0f).setDuration(320L).start()
        }
    }

    private fun select(track: PianoTrack) {
        selectedId = track.id
        AmbientSound.selectRemote(track)
        adapter.notifyDataSetChanged()
        preview(track)
    }

    private fun preview(track: PianoTrack) {
        if (previewId == track.id && previewPlayer?.isPlaying == true) {
            releasePreview()
            adapter.notifyDataSetChanged()
            return
        }
        releasePreview()
        previewId = track.id
        val player = MediaPlayer()
        previewPlayer = player
        runCatching {
            player.setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            val cached = AmbientSound.cachedFile(track.id)
            player.setDataSource(if (cached.exists()) cached.absolutePath else track.url)
            player.setOnPreparedListener { mp ->
                if (previewPlayer === mp) {
                    runCatching { mp.start() }
                    adapter.notifyDataSetChanged()
                }
            }
            player.setOnErrorListener { _, _, _ ->
                if (previewPlayer === player) {
                    Toast.makeText(context, "无法播放这首录音", Toast.LENGTH_SHORT).show()
                    releasePreview()
                }
                true
            }
            player.prepareAsync()
        }.onFailure {
            releasePreview()
            Toast.makeText(context, "无法连接曲库", Toast.LENGTH_SHORT).show()
        }
        adapter.notifyDataSetChanged()
    }

    private fun showInfo(track: PianoTrack) {
        val message = buildString {
            append(track.composer)
            append(" · ")
            append(track.performer)
            append("\n")
            append(duration(track.durationSeconds))
            append("  ·  ")
            append(track.license)
            append("\n\n")
            append("来源：Wikimedia Commons\n")
            append(track.source)
        }
        AlertDialog.Builder(context)
            .setTitle(track.title)
            .setMessage(message)
            .setPositiveButton("关闭", null)
            .setNeutralButton("打开来源") { _, _ ->
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(track.source)))
                }
            }
            .show()
    }

    private fun releasePreview() {
        previewPlayer?.let { runCatching { it.release() } }
        previewPlayer = null
        previewId = null
    }

    override fun dismiss() {
        releasePreview()
        super.dismiss()
        // The activity also sets an OnDismissListener, so this must live here:
        // resuming inside a listener would have been overwritten.
        AmbientSound.resumeAfterPreview()
    }

    private fun duration(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        return String.format(Locale.US, "%d:%02d", safe / 60, safe % 60)
    }

    private inner class TrackAdapter : BaseAdapter() {
        override fun getCount(): Int = PianoCatalog.tracks.size
        override fun getItem(position: Int): Any = PianoCatalog.tracks[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val holder: Holder
            val view: View
            if (convertView == null) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(context.dp(4f), context.dp(10f), context.dp(4f), context.dp(10f))
                }
                val index = TextView(context).apply {
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 9f)
                    setTextColor(palette.textTertiary)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                }
                val column = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                }
                val title = TextView(context).apply {
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTextColor(palette.text)
                    includeFontPadding = false
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }
                val sub = TextView(context).apply {
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 9f)
                    setTextColor(palette.textSecondary)
                    includeFontPadding = false
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(0, context.dp(3f), 0, 0)
                }
                column.addView(title)
                column.addView(sub)
                val time = TextView(context).apply {
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 9.5f)
                    setTextColor(palette.textTertiary)
                    includeFontPadding = false
                    gravity = Gravity.CENTER
                }
                val dot = TextView(context).apply {
                    text = "●"
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 8f)
                    setTextColor(palette.text)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                }
                row.addView(index, LinearLayout.LayoutParams(context.dp(26f), ViewGroup.LayoutParams.MATCH_PARENT))
                row.addView(column, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(time, LinearLayout.LayoutParams(context.dp(44f), ViewGroup.LayoutParams.WRAP_CONTENT))
                row.addView(dot, LinearLayout.LayoutParams(context.dp(20f), ViewGroup.LayoutParams.WRAP_CONTENT))
                holder = Holder(index, title, sub, time, dot)
                view = row
                view.tag = holder
            } else {
                view = convertView
                holder = convertView.tag as Holder
            }
            val track = PianoCatalog.tracks[position]
            holder.index.text = String.format(Locale.US, "%02d", position + 1)
            holder.title.text = track.title
            holder.sub.text = "${track.composer} · ${track.performer}"
            holder.time.text = duration(track.durationSeconds)
            val selected = track.id == selectedId
            holder.dot.visibility = if (selected) View.VISIBLE else View.INVISIBLE
            holder.title.setTextColor(if (selected) palette.text else palette.text)
            view.setBackgroundColor(if (selected) 0x12FFFFFF else Color.TRANSPARENT)
            if (previewId == track.id) {
                holder.sub.text = "${track.composer} · 正在试听"
            }
            return view
        }
    }

    private data class Holder(
        val index: TextView,
        val title: TextView,
        val sub: TextView,
        val time: TextView,
        val dot: TextView,
    )
}
