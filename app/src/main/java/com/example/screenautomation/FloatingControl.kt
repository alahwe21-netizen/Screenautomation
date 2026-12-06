// ASUMSI: package memakai com.example.screenautomation (sesuai repo saat ini).
package com.example.screenautomation

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Kontrol melayang: [grip geser] [-] [play/pause] [+] [kecepatan].
 * Hanya bicara ke [ScrollController]; tidak menyentuh AccessibilityService selain
 * memakai context-nya untuk membuat overlay.
 *
 * ASUMSI 1: [context] adalah context AccessibilityService, sehingga overlay bertipe
 *   TYPE_ACCESSIBILITY_OVERLAY (tidak butuh izin "tampil di atas aplikasi lain").
 * ASUMSI 2: posisi hanya diingat selama service hidup (tidak disimpan ke disk).
 * ASUMSI 3: swipe engine dimulai di tengah layar (x 50%, y 70%); jika pengguna
 *   menggeser kontrol ke titik itu, swipe akan mengenai kontrol ini.
 */
class FloatingControl(
    private val context: Context,
    private val controller: ScrollController,
    private val scope: CoroutineScope
) {

    companion object {
        private const val TAG = "FloatingControl"
        private const val SPEED_STEP = 0.25f
        private const val ACCENT = 0xFF2DD4BF.toInt()
        private const val ON_ACCENT = 0xFF00110E.toInt()
        private const val PILL_BG = 0xEB14181E.toInt()
        private const val PILL_STROKE = 0x33FFFFFF
    }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density

    private var rootView: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var playIcon: ImageView? = null
    private var speedLabel: TextView? = null
    private var observeJob: Job? = null

    private var posX = dp(8)
    private var posY = (context.resources.displayMetrics.heightPixels * 0.25f).toInt()

    fun show() {
        if (rootView != null) return
        val view = buildView()
        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = posX
            y = posY
        }
        try {
            windowManager.addView(view, layoutParams)
        } catch (e: Exception) {
            Log.w(TAG, "Gagal menampilkan kontrol melayang", e)
            return
        }
        rootView = view
        params = layoutParams

        observeJob = scope.launch {
            launch { controller.state.collect { renderState(it) } }
            launch { controller.speed.collect { renderSpeed(it) } }
        }
    }

    fun hide() {
        observeJob?.cancel()
        observeJob = null
        rootView?.let { runCatching { windowManager.removeView(it) } }
        rootView = null
        params = null
        playIcon = null
        speedLabel = null
    }

    private fun renderState(state: ScrollState) {
        val playing = state == ScrollState.SCROLLING || state == ScrollState.COUNTDOWN
        playIcon?.apply {
            setImageResource(
                if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            )
            contentDescription = context.getString(if (playing) R.string.pause else R.string.play)
        }
    }

    private fun renderSpeed(speed: Float) {
        speedLabel?.text = String.format(Locale.US, "%.2fx", speed)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildView(): LinearLayout {
        val pill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply {
                setColor(PILL_BG)
                cornerRadius = dp(32).toFloat()
                setStroke(dp(1), PILL_STROKE)
            }
        }

        val grip = TextView(context).apply {
            text = "≡"
            textSize = 22f
            setTextColor(0xFFB6BEC9.toInt())
            gravity = Gravity.CENTER
            contentDescription = context.getString(R.string.drag_handle)
            setOnTouchListener(DragListener())
        }
        pill.addView(grip, LinearLayout.LayoutParams(dp(32), dp(44)))

        pill.addView(stepButton("−", R.string.slower) {
            controller.setSpeed(controller.speed.value - SPEED_STEP)
        }, LinearLayout.LayoutParams(dp(36), dp(44)))

        val play = ImageView(context).apply {
            setImageResource(android.R.drawable.ic_media_play)
            setColorFilter(ON_ACCENT)
            setPadding(dp(11), dp(11), dp(11), dp(11))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ACCENT)
            }
            setOnClickListener { controller.togglePlayPause() }
        }
        playIcon = play
        pill.addView(play, LinearLayout.LayoutParams(dp(46), dp(46)).apply {
            marginStart = dp(2)
            marginEnd = dp(2)
        })

        pill.addView(stepButton("+", R.string.faster) {
            controller.setSpeed(controller.speed.value + SPEED_STEP)
        }, LinearLayout.LayoutParams(dp(36), dp(44)))

        val label = TextView(context).apply {
            textSize = 13f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            minWidth = dp(46)
        }
        speedLabel = label
        pill.addView(label, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(44)
        ))

        return pill
    }

    private fun stepButton(symbol: String, descriptionRes: Int, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = symbol
            textSize = 24f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            contentDescription = context.getString(descriptionRes)
            setOnClickListener { onClick() }
        }

    private fun dp(value: Int): Int = (value * density).toInt()

    /** Menggeser overlay lewat grip. */
    private inner class DragListener : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var touchX = 0f
        private var touchY = 0f

        override fun onTouch(v: View, event: MotionEvent): Boolean {
            val lp = params ?: return false
            return when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = startX + (event.rawX - touchX).toInt()
                    lp.y = startY + (event.rawY - touchY).toInt()
                    posX = lp.x
                    posY = lp.y
                    rootView?.let { runCatching { windowManager.updateViewLayout(it, lp) } }
                    true
                }
                else -> false
            }
        }
    }
}
