package app.undercut.data

import androidx.compose.ui.graphics.Color

private fun p(field: Long, ink: Long, edge: Long, button: Long, buttonInk: Long) =
    Palette(Color(field), Color(ink), Color(edge), Color(button), Color(buttonInk))

/** Each round takes the next palette. Field, text, track side, main button, its text. */
val Palettes = listOf(
    p(0xFF1E3BFF, 0xFFFFFFFF, 0xFFFFCF3F, 0xFFFFCF3F, 0xFF17141F),
    p(0xFFFF7847, 0xFF2B0714, 0xFF6B1238, 0xFF6B1238, 0xFFFFFFFF),
    p(0xFF0E6A4F, 0xFFF6FBE4, 0xFFF7B2D0, 0xFFF7B2D0, 0xFF17141F),
    p(0xFFBFE4F6, 0xFF0C2B3E, 0xFFFF7A59, 0xFF0C2B3E, 0xFFFFFFFF),
    p(0xFF6A2CF5, 0xFFFFFFFF, 0xFF7CF2C9, 0xFF7CF2C9, 0xFF17141F),
    p(0xFFFFD84A, 0xFF231A00, 0xFFFF4F8B, 0xFF231A00, 0xFFFFD84A),
    p(0xFF00A6A6, 0xFF00191A, 0xFFFFD84A, 0xFF00191A, 0xFFFFFFFF),
    p(0xFFFF4F8B, 0xFF2A0614, 0xFF7A0F3C, 0xFF2A0614, 0xFFFFFFFF),
)
