package com.asxar.brawlstars

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** Floating ASXAR companion menu. It does not modify Brawl Stars memory or game files. */
class OverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var root: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var expanded = false
    private var skinEnabled = false

    private val prefs by lazy { getSharedPreferences("asxar_skin_prefs", MODE_PRIVATE) }

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        skinEnabled = prefs.getBoolean("skin_changer_enabled", false)
        createOverlay()
    }

    private fun panelBackground(color: Int, radius: Float = 22f) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
        setStroke(1, Color.argb(70, 255, 255, 255))
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setPadding(10, 8, 10, 8)
    }

    private fun action(text: String, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = panelBackground(Color.rgb(65, 39, 83), 16f)
        setOnClickListener { onClick() }
    }

    private fun createOverlay() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(8, 8, 8, 8)
            background = panelBackground(Color.rgb(22, 18, 34), 22f)
        }

        val bubble = TextView(this).apply {
            text = "A"
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(255, 65, 108), Color.rgb(126, 74, 220))
            ).apply { shape = GradientDrawable.OVAL }
            setOnClickListener { togglePanel() }
        }
        bubble.layoutParams = LinearLayout.LayoutParams(dp(54), dp(54))
        container.addView(bubble)

        root = container
        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        params = WindowManager.LayoutParams(
            dp(70), dp(70), windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            x = dp(5)
            y = 0
        }

        // Drag the collapsed ASXAR bubble along the screen edge.
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        bubble.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params?.x ?: 0
                    startY = params?.y ?: 0
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val p = params ?: return@setOnTouchListener false
                    p.x = (startX + event.rawX - downX).toInt().coerceAtLeast(0)
                    p.y = (startY + event.rawY - downY).toInt()
                    windowManager.updateViewLayout(container, p)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val moved = kotlin.math.abs(event.rawX - downX) > dp(8).toFloat() ||
                        kotlin.math.abs(event.rawY - downY) > dp(8).toFloat()
                    if (!moved) view.performClick()
                    true
                }
                else -> false
            }
        }

        windowManager.addView(container, params)
    }

    private fun togglePanel() {
        val view = root ?: return
        if (expanded) {
            renderBubble(view)
            expanded = false
        } else {
            renderPanel(view)
            expanded = true
        }
        val p = params ?: return
        p.width = if (expanded) dp(270) else dp(70)
        p.height = if (expanded) WindowManager.LayoutParams.WRAP_CONTENT else dp(70)
        p.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        windowManager.updateViewLayout(view, p)
    }

    private fun renderBubble(view: LinearLayout) {
        view.removeAllViews()
        val bubble = TextView(this).apply {
            text = "A"
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(255, 65, 108), Color.rgb(126, 74, 220))
            ).apply { shape = GradientDrawable.OVAL }
            setOnClickListener { togglePanel() }
        }
        bubble.layoutParams = LinearLayout.LayoutParams(dp(54), dp(54))
        view.addView(bubble)
    }

    private fun renderPanel(view: LinearLayout) {
        view.removeAllViews()
        view.setPadding(dp(12), dp(10), dp(12), dp(10))
        view.addView(label("ASXAR  /  GAME MENU", 16f, Color.WHITE, true))
        view.addView(label("BRAWL STARS COMPANION", 9f, Color.rgb(255, 90, 130), true))

        val toggle = action(
            if (skinEnabled) "SKIN CHANGER: ON" else "SKIN CHANGER: OFF"
        ) {
            skinEnabled = !skinEnabled
            prefs.edit().putBoolean("skin_changer_enabled", skinEnabled).apply()
            Toast.makeText(
                this,
                if (skinEnabled) "ASXAR local skin selection enabled" else "Skin selection disabled",
                Toast.LENGTH_SHORT
            ).show()
            renderPanel(view)
        }
        view.addView(toggle, matchWidth())

        val savedSkin = prefs.getString("selected_skin_name", null)
        view.addView(label(
            if (savedSkin.isNullOrBlank()) "Selected skin: none" else "Selected: $savedSkin",
            11f, Color.LTGRAY
        ))
        view.addView(label(
            "Selection and preview are stored in ASXAR only. The live game appearance is unchanged.",
            10f, Color.rgb(255, 196, 112)
        ))

        view.addView(action("OPEN SKIN LIBRARY") {
            val intent = Intent(this, MainActivity::class.java).apply {
                putExtra("OPEN_LIBRARY", true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            startActivity(intent)
        }, matchWidth())
        view.addView(action("RETURN TO BRAWL STARS") {
            val gameIntent = packageManager.getLaunchIntentForPackage("com.supercell.brawlstars")
            if (gameIntent != null) {
                gameIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(gameIntent)
            } else {
                Toast.makeText(this, "Brawl Stars is not installed", Toast.LENGTH_SHORT).show()
            }
        }, matchWidth())
        view.addView(action("HIDE MENU") { togglePanel() }, matchWidth())
    }

    private fun matchWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(5); bottomMargin = dp(3) }


    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        root?.let { runCatching { windowManager.removeView(it) } }
        root = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
