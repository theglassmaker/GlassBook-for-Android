package com.glassbook.app.ui.theme

import androidx.compose.ui.graphics.Color

// Accent. GlassBook's orange is the one value that differs from GlassCast's
// purple; the value relationship between the three stops is the same.
val Orange500 = Color(0xFFFF9500)   // default
val Orange400 = Color(0xFFFFB454)
val Orange600 = Color(0xFFE07B00)
/**
 * The light-mode primary. #E07B00 measures 2.9:1 against #FAFAFA, under the
 * 3:1 a control needs to be seen; #CC7000 is the lightest orange that clears
 * it (3.4:1), so it stays orange rather than turning brown.
 */
val OrangeLight = Color(0xFFCC7000)
val Orange700 = Color(0xFFB86200)   // pressed
val Orange200 = Color(0xFFFFE0B8)

// Dark grounds. Dark is a gray, not black.
val DarkG0 = Color(0xFF17171B)
val DarkG1 = Color(0xFF1E1E23)
val DarkG2 = Color(0xFF24242A)
val DarkG3 = Color(0xFF2C2C33)
val DarkG4 = Color(0xFF35353D)
val DarkG5 = Color(0xFF44444E)

// Light grounds.
val LightG0 = Color(0xFFFAFAFA)
val LightG1 = Color(0xFFF3F3F5)
val LightG2 = Color(0xFFE7E7EB)
val LightG3 = Color(0xFFDCDCE2)

val TextPrimaryDark = Color(0xFFF7F7F9)
val TextSecondaryDark = Color(0xFFC4C4CE)
val TextPrimaryLight = Color(0xFF101014)
val TextSecondaryLight = Color(0xFF5C5C66)

/** One error color in both themes, as the token table has it. */
val ErrorRed = Color(0xFFFF453A)

// The names GlassCast's theme uses (1.0 shares its theme with GlassCast 2.2),
// for the same values above.
val AccentOrange = Orange500
val AccentOrangeLight = OrangeLight
val AccentOrangePressed = Orange700

val DarkGround0 = DarkG0
val DarkGround1 = DarkG1
val DarkGround2 = DarkG2
val DarkGround3 = DarkG3
val DarkGround4 = DarkG4
val DarkGround5 = DarkG5
val LightGround0 = LightG0
val LightGround1 = LightG1
val LightGround2 = LightG2
val LightGround3 = LightG3
val DarkTextPrimary = TextPrimaryDark
val DarkTextSecondary = TextSecondaryDark
val LightTextPrimary = TextPrimaryLight
val LightTextSecondary = TextSecondaryLight
