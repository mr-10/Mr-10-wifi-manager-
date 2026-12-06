package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.example.data.AccentPreset

@Immutable
data class Mr10Palette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val border: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val onAccentSoft: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color
)

object Mr10Colors {
    // Light ("Paper", default)
    val PaperBg = Color(0xFFF5F3EC)
    val PaperSurface = Color(0xFFFBFAF6)
    val PaperSurfaceAlt = Color(0xFFEEEBE1)
    val PaperBorder = Color(0xFFE2DED1)
    val PaperText = Color(0xFF2A2926)
    val PaperTextMuted = Color(0xFF6B675C) // >= 4.5:1 on PaperSurface & PaperBg

    // Dark ("Ink")
    val InkBg = Color(0xFF1F1E1C)
    val InkSurface = Color(0xFF292825)
    val InkSurfaceAlt = Color(0xFF33312D)
    val InkBorder = Color(0xFF3D3A35)
    val InkText = Color(0xFFECE9E0)
    val InkTextMuted = Color(0xFFA29E92)

    // Accents (Light & Dark variants)
    val ClayLight = Color(0xFFC96442)
    val ClaySoftLight = Color(0xFFF1DDD3)
    val ClayDark = Color(0xFFD97757)
    val ClaySoftDark = Color(0xFF3C2A22)

    val SageLight = Color(0xFF6B8F71)
    val SageSoftLight = Color(0xFFDDE8DF)
    val SageDark = Color(0xFF7FA886)
    val SageSoftDark = Color(0xFF243327)

    val DuskLight = Color(0xFF7A74B5)
    val DuskSoftLight = Color(0xFFE2E0F2)
    val DuskDark = Color(0xFF938DCC)
    val DuskSoftDark = Color(0xFF2B283D)

    val OceanLight = Color(0xFF4C7FA8)
    val OceanSoftLight = Color(0xFFD8E6F1)
    val OceanDark = Color(0xFF6799C2)
    val OceanSoftDark = Color(0xFF203140)

    // Semantic
    val Success = Color(0xFF4F8A5B)
    val SuccessDark = Color(0xFF6BA877)
    val Warning = Color(0xFFC98A2B)
    val WarningDark = Color(0xFFDDA142)
    val Danger = Color(0xFFB94A3E)
    val DangerDark = Color(0xFFD6675B)

    fun paletteFor(isDark: Boolean, preset: AccentPreset): Mr10Palette {
        val (accent, accentSoft, onAccent, onAccentSoft) = when (preset) {
            AccentPreset.CLAY -> if (isDark) {
                QuadColor(ClayDark, ClaySoftDark, Color(0xFF1F1E1C), Color(0xFFF3CFC1))
            } else {
                QuadColor(ClayLight, ClaySoftLight, Color(0xFFFBFAF6), Color(0xFF6D2E18))
            }
            AccentPreset.SAGE -> if (isDark) {
                QuadColor(SageDark, SageSoftDark, Color(0xFF1F1E1C), Color(0xFFCDE2D0))
            } else {
                QuadColor(SageLight, SageSoftLight, Color(0xFFFBFAF6), Color(0xFF28472D))
            }
            AccentPreset.DUSK -> if (isDark) {
                QuadColor(DuskDark, DuskSoftDark, Color(0xFF1F1E1C), Color(0xFFD7D4F3))
            } else {
                QuadColor(DuskLight, DuskSoftLight, Color(0xFFFBFAF6), Color(0xFF332E63))
            }
            AccentPreset.OCEAN -> if (isDark) {
                QuadColor(OceanDark, OceanSoftDark, Color(0xFF1F1E1C), Color(0xFFCBE1F2))
            } else {
                QuadColor(OceanLight, OceanSoftLight, Color(0xFFFBFAF6), Color(0xFF1D415E))
            }
        }

        return if (isDark) {
            Mr10Palette(
                isDark = true,
                bg = InkBg,
                surface = InkSurface,
                surfaceAlt = InkSurfaceAlt,
                border = InkBorder,
                text = InkText,
                textMuted = InkTextMuted,
                accent = accent,
                accentSoft = accentSoft,
                onAccent = onAccent,
                onAccentSoft = onAccentSoft,
                success = SuccessDark,
                successSoft = SuccessDark.copy(alpha = 0.14f),
                warning = WarningDark,
                warningSoft = WarningDark.copy(alpha = 0.14f),
                danger = DangerDark,
                dangerSoft = DangerDark.copy(alpha = 0.14f)
            )
        } else {
            Mr10Palette(
                isDark = false,
                bg = PaperBg,
                surface = PaperSurface,
                surfaceAlt = PaperSurfaceAlt,
                border = PaperBorder,
                text = PaperText,
                textMuted = PaperTextMuted,
                accent = accent,
                accentSoft = accentSoft,
                onAccent = onAccent,
                onAccentSoft = onAccentSoft,
                success = Success,
                successSoft = Success.copy(alpha = 0.12f),
                warning = Warning,
                warningSoft = Warning.copy(alpha = 0.12f),
                danger = Danger,
                dangerSoft = Danger.copy(alpha = 0.12f)
            )
        }
    }

    private data class QuadColor(
        val accent: Color,
        val soft: Color,
        val onAccent: Color,
        val onSoft: Color
    )
}
