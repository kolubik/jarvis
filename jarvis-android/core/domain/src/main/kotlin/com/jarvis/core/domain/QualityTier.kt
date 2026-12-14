package com.jarvis.core.domain

enum class QualityTier(val displayName: String, val targetFps: Int) {
    AUTO("Auto Adaptive", 60),
    ULTRA("Ultra (120Hz + Bloom)", 120),
    HIGH("High (60Hz + Bloom)", 60),
    MEDIUM("Medium (60Hz Fresnel)", 60),
    LOW("Low (30-60Hz Low-Spec)", 30)
}
