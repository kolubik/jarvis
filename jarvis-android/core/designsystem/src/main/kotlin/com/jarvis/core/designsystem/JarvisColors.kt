package com.jarvis.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.jarvis.core.domain.CoreState
import com.jarvis.core.domain.RiskTier

object JarvisPalette {
    val VoidBlack = Color(0xFF07090D)
    val ObsidianBase = Color(0xFF0B0F16)
    val ObsidianSurface = Color(0xFF101620)
    val ObsidianElevated = Color(0xFF17202E)
    val ObsidianOverlay = Color(0xCC0B0F16)

    val CyanCore = Color(0xFF06B6D4)
    val CyanBright = Color(0xFF22D3EE)
    val CyanDim = Color(0xFF0E7490)

    val EmeraldCore = Color(0xFF10B981)
    val EmeraldBright = Color(0xFF34D399)
    val EmeraldDim = Color(0xFF047857)

    val AmberWarning = Color(0xFFF59E0B)
    val AmberBright = Color(0xFFFBBF24)
    val CrimsonError = Color(0xFFEF4444)
    val CrimsonBright = Color(0xFFF87171)

    val SlateOffline = Color(0xFF64748B)
    val IndigoMuted = Color(0xFF6366F1)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)

    val Hairline = Color(0xFF222D3D)
    val HairlineBright = Color(0xFF334155)
    val HighContrastHairline = Color(0xFF38BDF8)
}

@Immutable
data class JarvisExtendedColors(
    val voidBackground: Color,
    val surfaceGlass: Color,
    val surfaceElevated: Color,
    val borderHairline: Color,
    val cyanAccent: Color,
    val emeraldAccent: Color,
    val warningAccent: Color,
    val errorAccent: Color,
    val offlineMuted: Color,
    val textMuted: Color,
    val highContrastMode: Boolean,
)

val StandardJarvisExtendedColors = JarvisExtendedColors(
    voidBackground = JarvisPalette.VoidBlack,
    surfaceGlass = JarvisPalette.ObsidianSurface.copy(alpha = 0.88f),
    surfaceElevated = JarvisPalette.ObsidianElevated,
    borderHairline = JarvisPalette.Hairline,
    cyanAccent = JarvisPalette.CyanCore,
    emeraldAccent = JarvisPalette.EmeraldCore,
    warningAccent = JarvisPalette.AmberWarning,
    errorAccent = JarvisPalette.CrimsonError,
    offlineMuted = JarvisPalette.SlateOffline,
    textMuted = JarvisPalette.TextMuted,
    highContrastMode = false,
)

val HighContrastJarvisExtendedColors = JarvisExtendedColors(
    voidBackground = Color(0xFF020408),
    surfaceGlass = Color(0xFF0C131E),
    surfaceElevated = Color(0xFF162235),
    borderHairline = JarvisPalette.HighContrastHairline,
    cyanAccent = JarvisPalette.CyanBright,
    emeraldAccent = JarvisPalette.EmeraldBright,
    warningAccent = JarvisPalette.AmberBright,
    errorAccent = JarvisPalette.CrimsonBright,
    offlineMuted = Color(0xFF94A3B8),
    textMuted = Color(0xFFCBD5E1),
    highContrastMode = true,
)

@Immutable
data class CoreStateAccent(
    val primary: Color,
    val secondary: Color,
    val label: String,
    val statusCode: String,
)

fun CoreState.accent(): CoreStateAccent = when (this) {
    CoreState.IDLE -> CoreStateAccent(
        primary = JarvisPalette.CyanCore,
        secondary = JarvisPalette.EmeraldCore,
        label = "Idle Standby",
        statusCode = "SYS.IDLE",
    )
    CoreState.LISTENING -> CoreStateAccent(
        primary = JarvisPalette.CyanBright,
        secondary = JarvisPalette.EmeraldBright,
        label = "Listening",
        statusCode = "AUDIO.RX",
    )
    CoreState.THINKING -> CoreStateAccent(
        primary = Color(0xFF38BDF8),
        secondary = JarvisPalette.EmeraldBright,
        label = "Reasoning",
        statusCode = "CORE.PROC",
    )
    CoreState.SPEAKING -> CoreStateAccent(
        primary = JarvisPalette.EmeraldBright,
        secondary = JarvisPalette.CyanBright,
        label = "Synthesizing",
        statusCode = "AUDIO.TX",
    )
    CoreState.EXECUTING -> CoreStateAccent(
        primary = JarvisPalette.EmeraldCore,
        secondary = Color(0xFF2DD4BF),
        label = "Executing Action",
        statusCode = "ACT.SYNC",
    )
    CoreState.CONFIRMATION -> CoreStateAccent(
        primary = JarvisPalette.AmberWarning,
        secondary = JarvisPalette.AmberBright,
        label = "Confirmation Required",
        statusCode = "GATE.HOLD",
    )
    CoreState.OFFLINE -> CoreStateAccent(
        primary = JarvisPalette.SlateOffline,
        secondary = Color(0xFF334155),
        label = "Offline Mode",
        statusCode = "NET.DOWN",
    )
    CoreState.ERROR -> CoreStateAccent(
        primary = JarvisPalette.CrimsonError,
        secondary = JarvisPalette.AmberWarning,
        label = "Fault Detected",
        statusCode = "ERR.GUARD",
    )
    CoreState.MUTED -> CoreStateAccent(
        primary = JarvisPalette.IndigoMuted,
        secondary = JarvisPalette.SlateOffline,
        label = "Audio Muted",
        statusCode = "MIC.MUTE",
    )
}

fun RiskTier.accentColor(): Color = when (this) {
    RiskTier.T0 -> JarvisPalette.EmeraldCore
    RiskTier.T1 -> JarvisPalette.CyanCore
    RiskTier.T2 -> JarvisPalette.AmberWarning
    RiskTier.T3 -> JarvisPalette.CrimsonError
}
