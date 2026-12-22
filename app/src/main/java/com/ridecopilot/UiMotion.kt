package com.ridecopilot

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.ProgressBar

/**
 * Shared motion & micro-interaction primitives inspired by physical ease-out choreography.
 * Respects system reduced-motion settings automatically via ValueAnimator.areAnimatorsEnabled().
 */
object UiMotion {

    val EASE_OUT = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    val EASE_IN = PathInterpolator(0.4f, 0f, 1f, 1f)

    fun isEnabled(): Boolean = ValueAnimator.areAnimatorsEnabled()

    fun animateTabEnter(view: View) {
        view.animate().cancel()
        if (!isEnabled()) {
            view.alpha = 1f
            view.translationY = 0f
            return
        }
        val dy = 10f * view.resources.displayMetrics.density
        view.alpha = 0f
        view.translationY = dy
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(180L)
            .setInterpolator(EASE_OUT)
            .start()
    }

    fun animateStepEnter(view: View, forward: Boolean) {
        view.animate().cancel()
        if (!isEnabled()) {
            view.alpha = 1f
            view.translationX = 0f
            return
        }
        val dx = (if (forward) 18f else -18f) * view.resources.displayMetrics.density
        view.alpha = 0f
        view.translationX = dx
        view.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(220L)
            .setInterpolator(EASE_OUT)
            .start()
    }

    fun animateProgress(bar: ProgressBar, targetProgress: Int) {
        val current = bar.progress
        if (!isEnabled() || current == targetProgress) {
            bar.progress = targetProgress
            return
        }
        ObjectAnimator.ofInt(bar, "progress", current, targetProgress).apply {
            duration = 260L
            interpolator = EASE_OUT
            start()
        }
    }

    fun animateOverlayEnter(view: View, fromBottom: Boolean) {
        view.animate().cancel()
        if (!isEnabled()) {
            view.alpha = 1f
            view.scaleX = 1f
            view.scaleY = 1f
            view.translationY = 0f
            return
        }
        val dy = (if (fromBottom) 18f else -18f) * view.resources.displayMetrics.density
        view.alpha = 0f
        view.scaleX = 0.96f
        view.scaleY = 0.96f
        view.translationY = dy
        view.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setDuration(240L)
            .setInterpolator(EASE_OUT)
            .start()
    }

    fun animateOverlayExit(view: View, fromBottom: Boolean, onEnd: () -> Unit) {
        view.animate().cancel()
        if (!isEnabled()) {
            onEnd()
            return
        }
        val dy = (if (fromBottom) 12f else -12f) * view.resources.displayMetrics.density
        view.animate()
            .alpha(0f)
            .scaleX(0.97f)
            .scaleY(0.97f)
            .translationY(dy)
            .setDuration(150L)
            .setInterpolator(EASE_IN)
            .withEndAction(onEnd)
            .start()
    }

    fun animateSectionToggle(view: View, show: Boolean) {
        view.animate().cancel()
        if (!isEnabled()) {
            view.visibility = if (show) View.VISIBLE else View.GONE
            view.alpha = 1f
            view.translationY = 0f
            return
        }
        val dy = 8f * view.resources.displayMetrics.density
        if (show) {
            view.alpha = 0f
            view.translationY = -dy
            view.visibility = View.VISIBLE
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(200L)
                .setInterpolator(EASE_OUT)
                .start()
        } else {
            view.animate()
                .alpha(0f)
                .translationY(-dy)
                .setDuration(140L)
                .setInterpolator(EASE_IN)
                .withEndAction {
                    view.visibility = View.GONE
                    view.alpha = 1f
                    view.translationY = 0f
                }
                .start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun attachPressScale(vararg views: View) {
        for (v in views) {
            v.setOnTouchListener { target, event ->
                if (!isEnabled() || !target.isEnabled) return@setOnTouchListener false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        target.animate()
                            .scaleX(0.97f)
                            .scaleY(0.97f)
                            .setDuration(90L)
                            .setInterpolator(EASE_OUT)
                            .start()
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        target.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(150L)
                            .setInterpolator(EASE_OUT)
                            .start()
                    }
                }
                false
            }
        }
    }
}
