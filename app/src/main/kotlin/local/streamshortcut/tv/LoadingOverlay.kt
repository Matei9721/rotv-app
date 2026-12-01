@file:Suppress("DEPRECATION") // Movie is deliberately retained for GIF support on API 26.

package local.streamshortcut.tv

import android.content.Context
import android.graphics.Canvas
import android.graphics.Movie
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.io.IOException
import kotlin.math.min
import kotlin.math.roundToInt

/** An opaque local screen that stays usable even when the stream's webpage fails. */
internal class LoadingOverlay(context: Context) : FrameLayout(context) {
    private val helperMessages: Array<String> = resources.getStringArray(R.array.loading_helpers)
    private val handler = Handler(Looper.getMainLooper())
    private val channelLabel: TextView
    private val headingLabel: TextView
    private val helperLabel: TextView
    private val controlsLabel: TextView
    private val tuningAnimation: TuningAnimation
    private var isLoading = false
    private var helperIndex = 0

    // An object expression implements an interface. "this" here is the Runnable itself.
    private val rotateHelper = object : Runnable {
        override fun run() {
            if (!isLoading || !isShown) return

            helperIndex = (helperIndex + 1) % helperMessages.size
            helperLabel.text = helperMessages[helperIndex]
            handler.postDelayed(this, HELPER_INTERVAL_MILLIS)
        }
    }

    init {
        setBackgroundColor(0xFF0C1421.toInt())
        isClickable = true // Prevent touches reaching page links beneath the cover.
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES

        val content = LinearLayout(context)
        content.orientation = LinearLayout.VERTICAL
        content.gravity = Gravity.CENTER
        content.setPadding(dp(32), 0, dp(32), 0)
        addView(content, LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))

        tuningAnimation = TuningAnimation(context)
        tuningAnimation.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        content.addView(tuningAnimation, LinearLayout.LayoutParams(dp(280), dp(168)))

        channelLabel = createText(size = 16, color = 0xFF62E0B4.toInt())
        channelLabel.setPadding(0, dp(16), 0, dp(8))
        content.addView(channelLabel)

        headingLabel = createText(size = 30, color = 0xFFF2F6FB.toInt())
        headingLabel.setTypeface(null, Typeface.BOLD)
        content.addView(headingLabel)

        helperLabel = createText(size = 16, color = 0xFFB2C1D3.toInt())
        helperLabel.setPadding(0, dp(12), 0, 0)
        helperLabel.maxLines = 3
        content.addView(helperLabel)

        controlsLabel = createText(size = 13, color = 0xFF9AABC0.toInt())
        controlsLabel.setPadding(dp(24), dp(12), dp(24), dp(24))
        addView(controlsLabel, LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        visibility = GONE
    }

    fun showLoading(channelName: String) {
        channelLabel.text = channelName
        headingLabel.setText(R.string.loading_title)
        helperLabel.text = helperMessages[helperIndex]
        controlsLabel.setText(R.string.loading_controls)
        isLoading = true
        visibility = VISIBLE
        bringToFront()
        resume()
    }

    @Suppress("DEPRECATION") // Also works on our oldest supported Android version.
    fun showError(message: String) {
        isLoading = false
        pause()
        headingLabel.setText(R.string.loading_error_title)
        helperLabel.text = message
        controlsLabel.setText(R.string.loading_error_controls)
        visibility = VISIBLE
        bringToFront()
        announceForAccessibility(resources.getString(R.string.loading_error_announcement, message))
    }

    fun hide() {
        isLoading = false
        pause()
        visibility = GONE
    }

    fun pause() {
        handler.removeCallbacks(rotateHelper)
        tuningAnimation.setRunning(false)
    }

    fun resume() {
        handler.removeCallbacks(rotateHelper)
        if (isLoading && isShown) {
            tuningAnimation.setRunning(true)
            handler.postDelayed(rotateHelper, HELPER_INTERVAL_MILLIS)
        }
    }

    override fun onDetachedFromWindow() {
        pause()
        super.onDetachedFromWindow()
    }

    private fun createText(size: Int, color: Int): TextView {
        val label = TextView(context)
        label.textSize = size.toFloat()
        label.setTextColor(color)
        label.gravity = Gravity.CENTER
        return label
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).roundToInt()
    }

    /** Movie decodes the GIF on API 26 too, without a second WebView or video decoder. */
    @Suppress("DEPRECATION")
    private class TuningAnimation(context: Context) : View(context) {
        private val movie: Movie? = loadMovie(context)
        private var isRunning = false
        private var startedAtMillis = 0L

        init {
            setLayerType(LAYER_TYPE_SOFTWARE, null)
        }

        fun setRunning(value: Boolean) {
            isRunning = value
            if (value) startedAtMillis = SystemClock.uptimeMillis()
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            // ?: returns the right side when the left side is null. Here it leaves onDraw.
            val animation = movie ?: return
            if (animation.width() == 0 || animation.height() == 0) return

            if (isRunning) {
                val elapsedMillis = SystemClock.uptimeMillis() - startedAtMillis
                val durationMillis = animation.duration().coerceAtLeast(1)
                animation.setTime((elapsedMillis % durationMillis).toInt())
            }

            val scale = min(
                width.toFloat() / animation.width(),
                height.toFloat() / animation.height(),
            )
            val savedCanvas = canvas.save()
            canvas.translate(
                (width - animation.width() * scale) / 2,
                (height - animation.height() * scale) / 2,
            )
            canvas.scale(scale, scale)
            animation.draw(canvas, 0f, 0f)
            canvas.restoreToCount(savedCanvas)

            if (isRunning && isShown) postInvalidateOnAnimation()
        }

        private fun loadMovie(context: Context): Movie? {
            return try {
                // use closes the stream even if decoding throws an exception.
                context.assets.open("loading/tuning.gif").use { input -> Movie.decodeStream(input) }
            } catch (exception: IOException) {
                null // The loading text remains usable when an animation cannot be decoded.
            }
        }
    }

    companion object {
        private const val HELPER_INTERVAL_MILLIS = 4_500L
    }
}
