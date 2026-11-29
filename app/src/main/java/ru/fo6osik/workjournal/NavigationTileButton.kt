package ru.fo6osik.workjournal

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.appcompat.widget.AppCompatButton
import androidx.core.graphics.drawable.DrawableCompat

/** Two-column navigation tile; grows for large fonts instead of clipping its label. */
class NavigationTileButton @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : AppCompatButton(context, attrs) {
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
    private val surface = GradientDrawable().apply { cornerRadius = dp(12).toFloat() }
    private var pulse: ValueAnimator? = null
    private val activeTile get() = id == R.id.buttonContinueHarvest
    private val green = Color.rgb(46, 125, 50)
    private val brightGreen = Color.rgb(54, 133, 57)

    init {
        background = RippleDrawable(ColorStateList.valueOf(0x22000000), surface, null)
        // minSdk 23: use the public platform View API, not restricted AppCompat APIs.
        backgroundTintList = null
        minWidth = 0
        minimumWidth = 0
        minHeight = 0
        minimumHeight = 0
        isAllCaps = false
        gravity = android.view.Gravity.CENTER
        textSize = 16f
        setPadding(dp(8), dp(12), dp(8), dp(12))
        compoundDrawablePadding = dp(8)
        setTextColor(if (activeTile) Color.WHITE else Color.rgb(34, 34, 34))
        surface.setColor(if (activeTile) green else Color.rgb(234, 234, 234))
        compoundDrawables.forEach { drawable ->
            if (drawable != null) DrawableCompat.setTint(
                drawable.mutate(), if (activeTile) Color.WHITE else Color.rgb(0, 133, 119)
            )
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.EXACTLY) {
            val target = maxOf(measuredWidth, measuredHeight)
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(
                if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.AT_MOST)
                    minOf(target, MeasureSpec.getSize(heightMeasureSpec)) else target,
                MeasureSpec.EXACTLY
            ))
        }
    }

    fun updatePulse(enabled: Boolean) {
        if (!activeTile) return
        if (!enabled || visibility != View.VISIBLE || !animationsAllowed()) {
            stopPulse()
            return
        }
        if (pulse != null) return
        pulse = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 5000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = android.view.animation.LinearInterpolator()
            val easing = AccelerateDecelerateInterpolator()
            val colors = ArgbEvaluator()
            addUpdateListener { animation ->
                val elapsed = animation.animatedValue as Float
                val progress = when {
                    elapsed < 0.2f -> elapsed / 0.2f
                    elapsed < 0.4f -> (0.4f - elapsed) / 0.2f
                    else -> 0f
                }
                surface.setColor(colors.evaluate(easing.getInterpolation(progress.coerceIn(0f, 1f)), green, brightGreen) as Int)
            }
            start()
        }
    }

    private fun animationsAllowed(): Boolean =
        if (Build.VERSION.SDK_INT >= 26) ValueAnimator.areAnimatorsEnabled()
        else Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

    private fun stopPulse() {
        pulse?.cancel()
        pulse = null
        if (activeTile) surface.setColor(green)
    }

    override fun onDetachedFromWindow() {
        stopPulse()
        super.onDetachedFromWindow()
    }
}
