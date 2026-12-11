package com.ken1dot.spartanlauncher.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import com.ken1dot.spartanlauncher.MetroRegular

private val defaults = Typography()

val Typography = Typography(
    bodyLarge = defaults.bodyLarge.copy(fontFamily = MetroRegular),
    titleLarge = defaults.titleLarge.copy(fontFamily = MetroRegular),
    labelLarge = defaults.labelLarge.copy(fontFamily = MetroRegular, fontWeight = FontWeight.Normal)
)
