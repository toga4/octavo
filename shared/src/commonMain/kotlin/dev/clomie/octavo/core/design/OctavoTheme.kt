package dev.clomie.octavo.core.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

object OctavoTheme {
    val colors: OctavoColors
        @Composable @ReadOnlyComposable
        get() = LocalOctavoColors.current

    val type: OctavoType
        @Composable @ReadOnlyComposable
        get() = LocalOctavoType.current
}

@Composable
fun OctavoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkOctavoColors else LightOctavoColors
    val type = rememberOctavoType()
    // Material の部品 (文字の入力・波紋など) にも同じ色を使う
    val scheme = if (darkTheme) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme =
            scheme.copy(
                primary = colors.text,
                onPrimary = colors.background,
                background = colors.background,
                onBackground = colors.text,
                surface = colors.background,
                onSurface = colors.text,
                onSurfaceVariant = colors.subtle,
                outline = colors.line,
                error = colors.removed,
            ),
    ) {
        CompositionLocalProvider(
            LocalOctavoColors provides colors,
            LocalOctavoType provides type,
            LocalContentColor provides colors.text,
        ) {
            ProvideTextStyle(type.body, content)
        }
    }
}
