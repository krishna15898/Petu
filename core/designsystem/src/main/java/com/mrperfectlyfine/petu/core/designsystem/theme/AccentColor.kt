package com.mrperfectlyfine.petu.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/**
 * The user's chosen accent colour (Settings > Theme) - applied as [PetuTheme]'s
 * Material accent roles over the app's always-light, white base. Distinct from
 * [AppTints], which are fixed per-mini-app icon colours that don't change with this.
 */
enum class AccentColor(
    val label: String,
    val primary: Color,
    val container: Color,
    val onContainer: Color,
) {
    LILAC("Lilac", PetuLavenderDeep, PetuLavenderContainer, PetuLavenderDeep),
    SKY("Sky", AccentSkyDeep, AccentSkyContainer, AccentSkyDeep),
    ROSE("Rose", AccentRoseDeep, AccentRoseContainer, AccentRoseDeep),
    AMBER("Amber", AccentAmberDeep, AccentAmberContainer, AccentAmberDeep),
    SAGE("Sage", AccentSageDeep, AccentSageContainer, AccentSageDeep),
}
