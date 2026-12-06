package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.Motion
import com.example.R
import com.example.ui.components.Mr10BrandMark
import com.example.ui.theme.LocalMr10Colors
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Mr10Type
import com.example.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(
    onFinished: () -> Unit
) {
    val colors = LocalMr10Colors.current
    val reduceMotion = LocalReduceMotion.current

    val ringProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val titleAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            delay(Motion.Dur.reducedFade.toLong() + 180L)
            onFinished()
        } else {
            val ringJob = launch {
                ringProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = Motion.Dur.hero, easing = Motion.Ease.out)
                )
            }
            val titleJob = launch {
                delay(120L)
                titleAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = Motion.Dur.base, easing = Motion.Ease.out)
                )
            }
            ringJob.join()
            titleJob.join()
            delay(180L)
            onFinished()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(164.dp),
                contentAlignment = Alignment.Center
            ) {
                val progress = ringProgress.value
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val maxR = size.minDimension / 2f
                    val ringRadii = listOf(maxR * 0.56f, maxR * 0.76f, maxR * 0.96f)
                    ringRadii.forEachIndexed { idx, targetR ->
                        val localP = ((progress - idx * 0.14f) / 0.72f).coerceIn(0f, 1f)
                        if (localP > 0f) {
                            drawCircle(
                                color = colors.accent.copy(alpha = (1f - localP * 0.65f) * 0.28f),
                                radius = targetR * (0.65f + 0.35f * localP),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }
                }

                Mr10BrandMark(
                    size = 76.dp,
                    tint = colors.accent,
                    arcAlpha1 = (ringProgress.value * 2.4f).coerceIn(0.25f, 1f),
                    arcAlpha2 = ((ringProgress.value - 0.18f) * 2.4f).coerceIn(0.15f, 1f),
                    arcAlpha3 = ((ringProgress.value - 0.36f) * 2.4f).coerceIn(0.10f, 1f),
                    sparkScale = (ringProgress.value * 1.15f).coerceIn(0.5f, 1f)
                )
            }

            Spacer(modifier = Modifier.height(Spacing.lg))

            Text(
                text = stringResource(R.string.app_name),
                style = Mr10Type.Display,
                color = colors.text,
                modifier = Modifier.alpha(titleAlpha.value)
            )
            Spacer(modifier = Modifier.height(Spacing.xs))
            Text(
                text = stringResource(R.string.app_tagline),
                style = Mr10Type.Caption,
                color = colors.textMuted,
                modifier = Modifier.alpha(titleAlpha.value)
            )
        }
    }
}
