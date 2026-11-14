package com.example.appblocker.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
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
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.appblocker.data.model.BlockSchedule
import com.example.appblocker.util.TimeScheduleValidator
import kotlin.random.Random

/**
 * Displays a full-screen TYPE_APPLICATION_OVERLAY directly via WindowManager.
 * This bypasses OEM background activity launch blocks (e.g. ColorOS BackgroundActivityStartController)
 * while requiring zero Accessibility permissions.
 */
class SystemOverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlayView: View? = null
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
                    "Stay focused on what matters."
                }

                val view = buildOverlayView(appName, timeRemaining, quote)
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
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
            setBackgroundColor(Color.parseColor("#F50B0F19"))
            setPadding(dp(28), dp(48), dp(28), dp(48))
            isFocusable = true
            isFocusableInTouchMode = true
            requestFocus()
        }

        val badge = TextView(context).apply {
            text = "🔒 FOCUS SESSION ACTIVE"
            setTextColor(Color.parseColor("#FB7185"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#26FB7185"))
                cornerRadius = dp(24).toFloat()
            }
        }
        root.addView(badge)

        val title = TextView(context).apply {
            text = "$appName is Restricted"
            setTextColor(Color.WHITE)
            textSize = 26f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, dp(8))
        }
        root.addView(title)

        val subtitle = TextView(context).apply {
            text = "Unlocks in $timeRemaining"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(28))
        }
        root.addView(subtitle)

        val quoteCard = TextView(context).apply {
            text = quote
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 16f
            setTypeface(null, Typeface.ITALIC)
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(20), dp(20), dp(20))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(16).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(32)
            }
        }
        root.addView(quoteCard)

        val homeButton = Button(context).apply {
            text = "I'll do something productive instead"
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            setPadding(dp(24), dp(16), dp(24), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#6366F1"))
                cornerRadius = dp(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                goHomeAndHide()
            }
        }
        root.addView(homeButton)

        return root
    }
}
