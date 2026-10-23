package com.uaybalam.adventio.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.pico.spatial.ui.design.ColorScheme
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.systemColorScheme
import com.uaybalam.adventio.core.theme.UiTheme

/** The genre theme of the story UI on screen; null on the lobby's, which is PicoTheme's look (2026-10-23). */
val LocalGenreTheme = staticCompositionLocalOf<GenreTheme?> { null }

/**
 * Gives [content] the [theme]'s look: [LocalGenreTheme], and a PicoTheme whose color scheme is the genre's
 * ([genreColorScheme]) so built-in components follow it too. On the lobby's theme the scheme and typography stay what they are. The structure is the same for every theme,
 * so switching keeps the composition.
 */
@Composable
fun AdventioGenreTheme(
    theme: UiTheme,
    content: @Composable () -> Unit,
) {
    val look = GenreThemes.of(theme)
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val current = PicoTheme.colorScheme
    val scheme = if (look == null) current else remember(look, context, configuration) { genreColorScheme(look.roles, context) }
    CompositionLocalProvider(LocalGenreTheme provides look) {
        PicoTheme(colorScheme = scheme, typography = PicoTheme.typography, content = content)
    }
}

/**
 * A genre's color scheme: all 16 PicoTheme roles named, the design's [roles] over systemColorScheme's, whose other
 * roles keep the system's adaptive colors (labelPrimaryLight stays light for the overlays on the video).
 */
private fun genreColorScheme(
    roles: GenreRoles,
    context: Context,
): ColorScheme {
    val system = systemColorScheme(context)
    return system.copy(
        fillPrimary = system.fillPrimary,
        fillSecondary = system.fillSecondary,
        fillTertiary = system.fillTertiary,
        fillLight = system.fillLight,
        labelPrimaryLight = system.labelPrimaryLight,
        labelPrimary = roles.labelPrimary,
        labelSecondary = roles.labelSecondary,
        labelTertiary = system.labelTertiary,
        labelQuaternary = system.labelQuaternary,
        lightenHover = system.lightenHover,
        lightenPressed = system.lightenPressed,
        error = roles.error,
        alert = roles.alert,
        passable = roles.passable,
        interaction = roles.interaction,
        dividerLine = roles.dividerLine,
    )
}

/**
 * The story UI's text styles (2026-10-23): the genre theme's ([GenreType]), or on the lobby's theme the PicoTheme role
 * each element has always used, so that look doesn't change. Styles a theme may set in capitals are [ThemedStyle]s.
 * Reading text still goes through AdventioType.reading (UI-15).
 */
object StoryType {
    private val type: GenreType? @Composable get() = LocalGenreTheme.current?.type

    val narration: TextStyle @Composable get() = type?.narration ?: PicoTheme.typography.bodyLarge

    /** The companion's rescue or fail line. */
    val notice: TextStyle @Composable get() = type?.notice ?: PicoTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)

    val hint: TextStyle @Composable get() = type?.hint ?: PicoTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic)

    val abilityLine: TextStyle @Composable get() = type?.abilityLine ?: PicoTheme.typography.bodyMedium

    val note: TextStyle @Composable get() = type?.note ?: PicoTheme.typography.bodyMedium

    /** The pause menu's caption, and the armed Restart's subtitle. */
    val caption: TextStyle @Composable get() = type?.caption ?: PicoTheme.typography.bodySmall

    val armedCaption: TextStyle @Composable get() = type?.armedCaption ?: PicoTheme.typography.bodySmall

    val option: TextStyle @Composable get() = type?.option ?: PicoTheme.typography.bodyLarge

    val faceText: TextStyle @Composable get() = type?.faceText ?: PicoTheme.typography.bodyMedium

    val countdown: TextStyle @Composable get() = type?.countdown ?: PicoTheme.typography.titleLarge

    /** The avatar's letter when the companion has no portrait. */
    val monogram: TextStyle @Composable get() = type?.monogram ?: PicoTheme.typography.titleLarge

    val name: ThemedStyle @Composable get() = type?.name ?: ThemedStyle(PicoTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))

    val headline: ThemedStyle @Composable get() = type?.headline ?: ThemedStyle(PicoTheme.typography.displayLarge)

    val paused: ThemedStyle @Composable get() = type?.paused ?: ThemedStyle(PicoTheme.typography.displayMedium)

    /** A flipped card's "You press on" or "A losing choice". */
    @Composable
    fun face(safe: Boolean): ThemedStyle = type?.let { if (safe) it.faceSafe else it.faceLosing } ?: ThemedStyle(PicoTheme.typography.displaySmall)

    /** The scene label over the scene dots. */
    val label: ThemedStyle @Composable get() = type?.label ?: ThemedStyle(PicoTheme.typography.labelLarge)

    val hintLabel: ThemedStyle @Composable get() = type?.hintLabel ?: ThemedStyle(PicoTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))

    val button: ThemedStyle @Composable get() = type?.button ?: ThemedStyle(PicoTheme.typography.titleLarge)

    val button2: ThemedStyle @Composable get() = type?.button2 ?: ThemedStyle(PicoTheme.typography.titleLarge)

    /** The header's ability button (a ButtonChip on the lobby's theme, which brings its own type). */
    val ability: ThemedStyle @Composable get() = type?.ability ?: ThemedStyle(PicoTheme.typography.titleLarge)

    val armed: ThemedStyle @Composable get() = type?.armed ?: ThemedStyle(PicoTheme.typography.titleLarge)

    val danger: ThemedStyle @Composable get() = type?.danger ?: ThemedStyle(PicoTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))

    val hurry: ThemedStyle @Composable get() = type?.hurry ?: ThemedStyle(PicoTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))

    /** On the screen region: "Paused" over the video, and the story's title chip. */
    val screenPaused: ThemedStyle @Composable get() = type?.screenPaused ?: ThemedStyle(PicoTheme.typography.displayMedium)

    val titleChip: ThemedStyle @Composable get() = type?.titleChip ?: ThemedStyle(PicoTheme.typography.labelLarge)
}
