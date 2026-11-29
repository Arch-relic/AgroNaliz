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
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.DrawableCompat

/** Two-column navigation tile; grows for large fonts instead of clipping its label. */
class NavigationTileButton @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : AppCompatButton(context, attrs) {
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
    private var pulse: ValueAnimator? = null
    private val activeTile get() = id == R.id.buttonContinueHarvest
    private val green = Color.rgb(46, 125, 50)
    private val brightGreen = Color.rgb(54, 133, 57)

    private val surface = GradientDrawable().apply {
        cornerRadius = dp(12).toFloat()
        setColor(if (activeTile) green else Color.rgb(234, 234, 234))
        if (!activeTile) setStroke(dp(1), Color.rgb(209, 213, 211))
    }
    private val tileIcon: Drawable? = compoundDrawables[1]?.mutate()
    private val iconGap get() = if (tileIcon == null) 0 else dp(10)
    private val iconHeight get() = tileIcon?.intrinsicHeight?.coerceAtLeast(0) ?: 0

    init {
        // Draw the tile surface ourselves, so AppCompat background tint cannot
        // erase or recolor it. Keep the standard button interaction via a foreground ripple.
        background = null
        val mask = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(Color.WHITE)
        }
        foreground = RippleDrawable(ColorStateList.valueOf(0x22000000), null, mask)
        stateListAnimator = null
        elevation = 0f
        minWidth = 0
        minimumWidth = 0
        minHeight = 0
        minimumHeight = 0
        isAllCaps = false
        gravity = android.view.Gravity.CENTER
        textSize = 16f
        setPadding(dp(8), dp(12), dp(8), dp(12))
        setTextColor(if (activeTile) Color.WHITE else Color.rgb(34, 34, 34))
        tileIcon?.let { DrawableCompat.setTint(it, if (activeTile) Color.WHITE else Color.rgb(0, 133, 119)) }
        setCompoundDrawables(null, null, null, null)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Measure the text alone; reserve space for the manually centered icon.
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        val desired = maxOf(measuredWidth, measuredHeight + iconHeight + iconGap)
        val height = resolveSize(desired, heightMeasureSpec)
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        surface.setBounds(0, 0, w, h)
    }

    override fun onDraw(canvas: Canvas) {
        // TextView can scroll its text internally. Paint the surface and icon in view coordinates.
        val surfaceSave = canvas.save()
        canvas.translate(scrollX.toFloat(), scrollY.toFloat())
        surface.draw(canvas)
        canvas.restoreToCount(surfaceSave)
        val icon = tileIcon
        if (icon == null) {
            super.onDraw(canvas)
            return
        }
        val textHeight = layout?.height ?: 0
        val groupHeight = iconHeight + iconGap + textHeight
        val top = (height - groupHeight) / 2
        val left = (width - icon.intrinsicWidth) / 2
        icon.setBounds(left, top, left + icon.intrinsicWidth, top + iconHeight)
        val iconSave = canvas.save()
        canvas.translate(scrollX.toFloat(), scrollY.toFloat())
        icon.draw(canvas)
        canvas.restoreToCount(iconSave)
        val save = canvas.save()
        canvas.translate(0f, (iconHeight + iconGap) / 2f)
        super.onDraw(canvas)
        canvas.restoreToCount(save)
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
                invalidate()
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
        if (activeTile) {
            surface.setColor(green)
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        stopPulse()
        super.onDetachedFromWindow()
    }
}
