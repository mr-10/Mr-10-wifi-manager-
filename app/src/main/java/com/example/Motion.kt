package com.example

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Centralized motion tokens for Mr. 10 WiFi.
 * All animation durations, easings, springs, and stagger timings live here.
 */
object Motion {
    object Dur {
        const val instant: Int = 100
        const val fast: Int = 180
        const val base: Int = 260
        const val slow: Int = 400
        const val hero: Int = 600
        const val reducedFade: Int = 120
        const val pulseRing: Int = 800
        const val successTint: Int = 900
        const val successCheck: Int = 300
        const val errorShake: Int = 220
        const val typewriterPerCharMs: Long = 25L
    }

    object Ease {
        val out = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
        val inOut = CubicBezierEasing(0.45f, 0f, 0.55f, 1f)
        val spring = spring<Float>(
            dampingRatio = 0.85f,
            stiffness = 300f
        )
        val springSnappy = spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        )
    }

    object Stagger {
        const val step: Int = 40
    }

    fun isSystemAnimationsRemoved(context: Context): Boolean {
        return try {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        } catch (_: Exception) {
            false
        }
    }

    fun shouldReduceMotion(context: Context, inAppReduceMotion: Boolean): Boolean {
        return inAppReduceMotion || isSystemAnimationsRemoved(context)
    }

    fun <T> tweenOut(durationMillis: Int = Dur.base, reduced: Boolean = false) =
        tween<T>(
            durationMillis = if (reduced) Dur.reducedFade else durationMillis,
            easing = Ease.out
        )

    fun <T> tweenInOut(durationMillis: Int = Dur.base, reduced: Boolean = false) =
        tween<T>(
            durationMillis = if (reduced) Dur.reducedFade else durationMillis,
            easing = Ease.inOut
        )
}
