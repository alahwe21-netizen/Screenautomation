package com.example.screenautomation

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.SeekBar
import android.widget.TextView
import androidx.annotation.DrawableRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

class FloatingControlService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val scrollController get() = AppGraph.scrollController

    private lateinit var windowManager: WindowManager
    private lateinit var floatingView: View
    private lateinit var windowParams: WindowManager.LayoutParams

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!::floatingView.isInitialized) {
            showFloatingControl()
        }
        return START_STICKY
    }

    private fun showFloatingControl() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        floatingView = layoutInflater.inflate(R.layout.floating_control, null)
        windowParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }

        val playPauseButton = floatingView.findViewById<View>(R.id.btnPlayPause)
        val speedSeekBar = floatingView.findViewById<SeekBar>(R.id.seekSpeed)
        val speedLabel = floatingView.findViewById<TextView>(R.id.tvSpeedLabel)
        val closeButton = floatingView.findViewById<View>(R.id.btnClose)

        speedSeekBar.min = 50
        speedSeekBar.max = 200
        speedSeekBar.progress = 100
        speedLabel.text = speedLabelFor(1.0f)

        playPauseButton.setOnClickListener {
            scrollController.togglePlayPause()
        }

        speedSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val speed = progress / 100f
                scrollController.setSpeed(speed)
                speedLabel.text = speedLabelFor(speed)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        closeButton.setOnClickListener {
            stopSelf()
        }

        attachDragListener(floatingView)
        windowManager.addView(floatingView, windowParams)

        serviceScope.launch {
            scrollController.state.collectLatest { state ->
                val icon = when (state) {
                    ScrollState.COUNTDOWN, ScrollState.SCROLLING -> android.R.drawable.ic_media_pause
                    ScrollState.IDLE, ScrollState.PAUSED, ScrollState.STOPPED -> android.R.drawable.ic_media_play
                }
                setButtonIcon(playPauseButton, icon)
            }
        }
    }

    private fun attachDragListener(view: View) {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = windowParams.x
                    initialY = windowParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    windowParams.x = initialX + (event.rawX - initialTouchX).roundToInt()
                    windowParams.y = initialY + (event.rawY - initialTouchY).roundToInt()
                    windowManager.updateViewLayout(view, windowParams)
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
    }

    private fun setButtonIcon(view: View, @DrawableRes iconRes: Int) {
        if (view is ImageButton) {
            view.setImageResource(iconRes)
        } else {
            view.setBackgroundResource(iconRes)
        }
    }

    private fun speedLabelFor(speed: Float): String =
        String.format(Locale.US, "%.1fx", speed)

    override fun onDestroy() {
        if (::floatingView.isInitialized) {
            runCatching { windowManager.removeView(floatingView) }
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
