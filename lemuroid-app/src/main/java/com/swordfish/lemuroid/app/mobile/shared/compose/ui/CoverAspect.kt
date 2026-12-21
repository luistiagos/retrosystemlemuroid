package com.swordfish.lemuroid.app.mobile.shared.compose.ui

/**
 * Which covers are shown whole instead of cropped to the box.
 *
 * The cover boxes are portrait (3:4 grid and TV cards, 1:1 download dialog) and crop the image to fill them. A cover
 * wider than tall loses half of itself that way: title/in-game screens used as covers (4:3, 1.33) and the US SNES/N64
 * boxes (~1.4) show ~55% of their width. Those are drawn whole ("fit") over the system tone instead.
 *
 * Threshold 1.1, not 1.0: Dreamcast/PS1 cases measure 1.0–1.05 and would split one grid between fit and crop.
 * Measured on the manifest covers in romsrepository `docs/backlog/2026-12-12-estrategia-metadados-e-capas.md` §14.62.
 */
object CoverAspect {
    const val FIT_MIN_RATIO = 1.1f

    /** True for a cover to draw whole. Unknown sizes (0, negative, NaN) keep the crop. */
    fun isWide(
        width: Float,
        height: Float,
    ): Boolean = width > 0f && height > 0f && width / height >= FIT_MIN_RATIO
}
