package com.example.appblocker.ui

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import com.example.appblocker.util.TimeScheduleValidator
import kotlin.random.Random

/**
 * Displays a modern, serene full-screen TYPE_APPLICATION_OVERLAY directly via WindowManager.
 * Bypasses OEM background activity launch blocks (e.g. ColorOS BAL_BLOCK) while keeping
 * the `:interceptor` process lightweight and free of Accessibility permissions.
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

    fun show(
        packageName: String,
        schedule: BlockSchedule,
        quotes: List<String>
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

                val view = buildOverlayView(appName, timeRemaining, quote)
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
                Log.d(TAG, "Displayed system overlay for $packageName")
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
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(homeIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Error navigating home", e)
        }
        hideInternal()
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
        quote: String
    ): View {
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
            setBackgroundColor(Color.parseColor("#FA090D16"))
            setPadding(dp(28), dp(48), dp(28), dp(48))
            isFocusable = true
            isFocusableInTouchMode = true
            requestFocus()
            alpha = 0f
            translationY = dp(20).toFloat()
        }

        // Smooth entrance animation
        root.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(240L)
            .setInterpolator(DecelerateInterpolator())
            .start()

        // 1. Top status pill
        val badge = TextView(context).apply {
            text = "●  FOCUS SESSION ACTIVE"
            setTextColor(Color.parseColor("#A5B4FC"))
            textSize = 11.5f
            letterSpacing = 0.08f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#162038"))
                setStroke(dp(1), Color.parseColor("#2A3A5C"))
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

        // 2. Animated FocusGuard Shield + Breathing Halo View
        val emblemView = BreathingShieldView(context).apply {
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
            setTextColor(Color.parseColor("#F8FAFC"))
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
            setTextColor(Color.parseColor("#94A3B8"))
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
                setColor(Color.parseColor("#111827"))
                setStroke(dp(1), Color.parseColor("#1F2937"))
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
            setTextColor(Color.parseColor("#818CF8"))
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(2))
        }
        quoteContainer.addView(quoteMark)

        val quoteText = TextView(context).apply {
            text = quote
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 15.5f
            setLineSpacing(dp(4).toFloat(), 1.15f)
            setTypeface(null, Typeface.ITALIC)
            gravity = Gravity.CENTER
        }
        quoteContainer.addView(quoteText)
        root.addView(quoteContainer)

        // 5. Primary Action Button
        val homeButton = Button(context).apply {
            text = "Return to Home"
            setTextColor(Color.WHITE)
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            stateListAnimator = null
            setPadding(dp(24), dp(16), dp(24), dp(16))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#6366F1"), Color.parseColor("#4F46E5"))
            ).apply {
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

        val footerHint = TextView(context).apply {
            text = "Take a breath. Your attention is worth protecting."
            setTextColor(Color.parseColor("#64748B"))
            textSize = 12.5f
            gravity = Gravity.CENTER
        }
        root.addView(footerHint)

        return root
    }

    /**
     * Lightweight Canvas view rendering the FocusGuard Shield emblem with a subtle
     * breathing halo ring.
     */
    private class BreathingShieldView(context: Context) : View(context) {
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
            color = Color.parseColor("#162038")
        }
        private val shieldStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val aperturePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor("#F8FAFC")
        }
        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#22D3EE")
        }
        private val shieldPath = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val cy = h / 2f

            // Breathing halo
            val haloRadius = (w * 0.36f) + (w * 0.11f * pulseProgress)
            val haloAlpha = (28 + (36 * (1f - pulseProgress))).toInt()
            outerHaloPaint.color = Color.argb(haloAlpha, 99, 102, 241)
            canvas.drawCircle(cx, cy, haloRadius, outerHaloPaint)

            val ringRadius = (w * 0.33f) + (w * 0.06f * pulseProgress)
            val ringAlpha = (50 + (70 * (1f - pulseProgress))).toInt()
            innerRingPaint.color = Color.argb(ringAlpha, 34, 211, 238)
            canvas.drawCircle(cx, cy, ringRadius, innerRingPaint)

            // Shield geometry centered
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
                intArrayOf(
                    Color.parseColor("#A5B4FC"),
                    Color.parseColor("#6366F1"),
                    Color.parseColor("#22D3EE")
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(shieldPath, shieldStrokePaint)

            // Aperture ring + core dot
            aperturePaint.strokeWidth = w * 0.026f
            canvas.drawCircle(cx, cy - h * 0.01f, w * 0.085f, aperturePaint)
            canvas.drawCircle(cx, cy - h * 0.01f, w * 0.034f, corePaint)
        }
    }
}
