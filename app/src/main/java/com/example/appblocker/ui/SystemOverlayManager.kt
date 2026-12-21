package com.example.appblocker.ui

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.appblocker.data.model.BlockSchedule
import com.example.appblocker.ui.theme.AppThemeStyle
import com.example.appblocker.util.TimeScheduleValidator
import kotlin.random.Random

/**
 * Displays a full-screen Monochrome TYPE_APPLICATION_OVERLAY directly via WindowManager,
 * adapting automatically to the device's Light (White) / Dark (Black) system mode.
 */
class SystemOverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlayView: View? = null
    private var breathingAnimator: ValueAnimator? = null
    private var currentBlockedPackage: String? = null

    companion object {
        private const val TAG = "SystemOverlayManager"
    }

    val isShowing: Boolean
        get() = overlayView != null

    private fun isDarkMode(): Boolean {
        val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return nightMask == Configuration.UI_MODE_NIGHT_YES
    }

    fun show(
        packageName: String,
        schedule: BlockSchedule,
        quotes: List<String>,
        themeStyle: AppThemeStyle = AppThemeStyle.MONOCHROME,
        semiStrictMinutes: Int? = null,
        passesRemaining: Int = 0,
        onUsePass: (() -> Unit)? = null
    ) {
        mainHandler.post {
            if (overlayView != null && currentBlockedPackage == packageName) {
                return@post
            }
            hideInternal()

            try {
                val appName = resolveAppName(packageName)
                val duration = TimeScheduleValidator.getTimeRemaining(schedule)
                val timeRemaining = if (duration != null) {
                    val hours = duration.toHours()
                    val mins = duration.toMinutes() % 60
                    if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
                } else {
                    "until session ends"
                }
                val quote = if (quotes.isNotEmpty()) {
                    quotes[Random.nextInt(quotes.size)]
                } else {
                    "Your attention is your most valuable asset."
                }

                val view = buildOverlayView(
                    appName = appName,
                    timeRemaining = timeRemaining,
                    quote = quote,
                    isDark = isDarkMode(),
                    themeStyle = themeStyle,
                    semiStrictMinutes = semiStrictMinutes,
                    passesRemaining = passesRemaining,
                    onUsePass = onUsePass
                )
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        @Suppress("DEPRECATION")
                        WindowManager.LayoutParams.FLAG_FULLSCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.CENTER
                }

                windowManager.addView(view, params)
                overlayView = view
                currentBlockedPackage = packageName
                Log.d(TAG, "Displayed system overlay for $packageName (dark=${isDarkMode()})")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to display system overlay", e)
            }
        }
    }

    fun hide() {
        mainHandler.post {
            hideInternal()
        }
    }

    private fun hideInternal() {
        breathingAnimator?.cancel()
        breathingAnimator = null
        val view = overlayView ?: return
        try {
            windowManager.removeView(view)
        } catch (e: Exception) {
            Log.e(TAG, "Error removing overlay view", e)
        } finally {
            overlayView = null
            currentBlockedPackage = null
        }
    }

    private fun goHomeAndHide() {
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            }
            context.startActivity(homeIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Error navigating home", e)
        }
        // Do NOT blindly call hideInternal() here: if the OS blocks background startActivity
        // (e.g. ColorOS BAL_BLOCK), hiding the overlay would expose the blocked app.
        // BlockerMonitorService automatically calls hide() once the foreground app changes to Home.
    }

    private fun resolveAppName(packageName: String): String {
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }

    private fun buildOverlayView(
        appName: String,
        timeRemaining: String,
        quote: String,
        isDark: Boolean,
        themeStyle: AppThemeStyle,
        semiStrictMinutes: Int?,
        passesRemaining: Int,
        onUsePass: (() -> Unit)?
    ): View {
        val isEmerald = themeStyle == AppThemeStyle.EMERALD
        val bgHex = if (isDark) "#FA000000" else "#FAFFFFFF"
        val cardHex = if (isDark) "#121214" else "#F4F4F5"
        val borderHex = if (isDark) "#27272A" else "#E4E4E7"
        val primaryTextHex = if (isDark) "#FAFAFA" else "#09090B"
        val secondaryTextHex = if (isDark) "#A1A1AA" else "#52525B"
        val mutedTextHex = "#71717A"
        val pillBgHex = when {
            isEmerald && isDark -> "#064E3B"
            isEmerald && !isDark -> "#ECFDF5"
            isDark -> "#3F1D1D"
            else -> "#FEF2F2"
        }
        val pillBorderHex = when {
            isEmerald && isDark -> "#065F46"
            isEmerald && !isDark -> "#A7F3D0"
            isDark -> "#7F1D1D"
            else -> "#FECACA"
        }
        val pillTextHex = when {
            isEmerald && isDark -> "#6EE7B7"
            isEmerald && !isDark -> "#047857"
            isDark -> "#FCA5A5"
            else -> "#DC2626"
        }
        val btnBgHex = when {
            isEmerald && isDark -> "#10B981"
            isEmerald && !isDark -> "#059669"
            isDark -> "#FAFAFA"
            else -> "#18181B"
        }
        val btnTextHex = when {
            isEmerald && isDark -> "#052E16"
            isEmerald && !isDark -> "#FFFFFF"
            isDark -> "#09090B"
            else -> "#FFFFFF"
        }

        val root = object : LinearLayout(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    goHomeAndHide()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor(bgHex))
            setPadding(dp(28), dp(48), dp(28), dp(48))
            isFocusable = true
            isFocusableInTouchMode = true
            requestFocus()
            alpha = 0f
            translationY = dp(20).toFloat()
        }

        root.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(240L)
            .setInterpolator(DecelerateInterpolator())
            .start()

        // 1. Top status pill
        val badge = TextView(context).apply {
            text = "●  FOCUS SESSION ACTIVE"
            setTextColor(Color.parseColor(pillTextHex))
            textSize = 11.5f
            letterSpacing = 0.08f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(pillBgHex))
                setStroke(dp(1), Color.parseColor(pillBorderHex))
                cornerRadius = dp(24).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(28)
            }
        }
        root.addView(badge)

        // 2. Animated FocusGuard Monochrome Shield + Breathing Halo View
        val emblemView = BreathingShieldView(context, isDark).apply {
            layoutParams = LinearLayout.LayoutParams(dp(120), dp(120)).apply {
                bottomMargin = dp(24)
            }
        }
        root.addView(emblemView)

        breathingAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 3800L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { anim ->
                emblemView.pulseProgress = anim.animatedValue as Float
                emblemView.invalidate()
            }
            start()
        }

        // 3. Clear, calm blocked-app header
        val title = TextView(context).apply {
            text = "$appName is paused"
            setTextColor(Color.parseColor(primaryTextHex))
            textSize = 27f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        }
        root.addView(title)

        val subtitle = TextView(context).apply {
            text = "Unlocks in $timeRemaining  •  Stay intentional"
            setTextColor(Color.parseColor(secondaryTextHex))
            textSize = 14.5f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(32)
            }
        }
        root.addView(subtitle)

        // 4. Elevated Mindful Quote Card
        val quoteContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(22))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(cardHex))
                setStroke(dp(1), Color.parseColor(borderHex))
                cornerRadius = dp(20).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(32)
            }
        }

        val quoteMark = TextView(context).apply {
            text = "“"
            setTextColor(Color.parseColor(secondaryTextHex))
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(2))
        }
        quoteContainer.addView(quoteMark)

        val quoteText = TextView(context).apply {
            text = quote
            setTextColor(Color.parseColor(primaryTextHex))
            textSize = 15.5f
            setLineSpacing(dp(4).toFloat(), 1.15f)
            setTypeface(null, Typeface.ITALIC)
            gravity = Gravity.CENTER
        }
        quoteContainer.addView(quoteText)
        root.addView(quoteContainer)

        // 5. Primary Monochrome Action Button
        val homeButton = Button(context).apply {
            text = "Return to Home"
            setTextColor(Color.parseColor(btnTextHex))
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            stateListAnimator = null
            setPadding(dp(24), dp(16), dp(24), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(btnBgHex))
                cornerRadius = dp(16).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(16)
            }
            setOnClickListener {
                goHomeAndHide()
            }
        }
        root.addView(homeButton)

        if (semiStrictMinutes != null && passesRemaining > 0 && onUsePass != null) {
            val passButton = Button(context).apply {
                text = "Use ${semiStrictMinutes}m Pass ($passesRemaining/2 left)"
                setTextColor(Color.parseColor(primaryTextHex))
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                isAllCaps = false
                stateListAnimator = null
                setPadding(dp(24), dp(14), dp(24), dp(14))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(cardHex))
                    setStroke(dp(1), Color.parseColor(borderHex))
                    cornerRadius = dp(16).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(16)
                }
                setOnClickListener {
                    onUsePass()
                }
            }
            root.addView(passButton)
        } else if (semiStrictMinutes != null && passesRemaining <= 0) {
            val limitNote = TextView(context).apply {
                text = "Semi-strict limit reached (0/2 passes left this session)"
                setTextColor(Color.parseColor(pillTextHex))
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(10)
                }
            }
            root.addView(limitNote)
        }

        val footerHint = TextView(context).apply {
            text = "Take a breath. Your attention is worth protecting."
            setTextColor(Color.parseColor(mutedTextHex))
            textSize = 12.5f
            gravity = Gravity.CENTER
        }
        root.addView(footerHint)

        return root
    }

    /**
     * Lightweight Canvas view rendering the FocusGuard Shield emblem with a subtle
     * monochrome breathing halo ring.
     */
    private class BreathingShieldView(context: Context, private val isDark: Boolean) : View(context) {
        var pulseProgress: Float = 0f

        private val outerHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        private val shieldFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor(if (isDark) "#121214" else "#F4F4F5")
        }
        private val shieldStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val aperturePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor(if (isDark) "#FAFAFA" else "#18181B")
        }
        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor(if (isDark) "#FAFAFA" else "#18181B")
        }
        private val shieldPath = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val cy = h / 2f

            val haloRgb = if (isDark) 250 else 24
            val haloRadius = (w * 0.36f) + (w * 0.11f * pulseProgress)
            val haloAlpha = (18 + (28 * (1f - pulseProgress))).toInt()
            outerHaloPaint.color = Color.argb(haloAlpha, haloRgb, haloRgb, haloRgb)
            canvas.drawCircle(cx, cy, haloRadius, outerHaloPaint)

            val ringRadius = (w * 0.33f) + (w * 0.06f * pulseProgress)
            val ringAlpha = (36 + (54 * (1f - pulseProgress))).toInt()
            innerRingPaint.color = Color.argb(ringAlpha, haloRgb, haloRgb, haloRgb)
            canvas.drawCircle(cx, cy, ringRadius, innerRingPaint)

            val sw = w * 0.44f
            val sh = h * 0.48f
            val left = cx - sw / 2f
            val right = cx + sw / 2f
            val top = cy - sh / 2f
            val bottom = cy + sh / 2f

            shieldPath.reset()
            shieldPath.moveTo(cx, top)
            shieldPath.lineTo(right, top + sh * 0.18f)
            shieldPath.lineTo(right, top + sh * 0.50f)
            shieldPath.cubicTo(
                right, top + sh * 0.76f,
                cx + sw * 0.22f, bottom - sh * 0.06f,
                cx, bottom
            )
            shieldPath.cubicTo(
                cx - sw * 0.22f, bottom - sh * 0.06f,
                left, top + sh * 0.76f,
                left, top + sh * 0.50f
            )
            shieldPath.lineTo(left, top + sh * 0.18f)
            shieldPath.close()

            canvas.drawPath(shieldPath, shieldFillPaint)

            shieldStrokePaint.strokeWidth = w * 0.032f
            shieldStrokePaint.shader = LinearGradient(
                left, top, right, bottom,
                if (isDark) {
                    intArrayOf(Color.parseColor("#FFFFFF"), Color.parseColor("#A1A1AA"))
                } else {
                    intArrayOf(Color.parseColor("#09090B"), Color.parseColor("#52525B"))
                },
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(shieldPath, shieldStrokePaint)

            aperturePaint.strokeWidth = w * 0.026f
            canvas.drawCircle(cx, cy - h * 0.01f, w * 0.085f, aperturePaint)
            canvas.drawCircle(cx, cy - h * 0.01f, w * 0.034f, corePaint)
        }
    }
}
