package com.mini.pi.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object MiniPiShapes {
    val sm = RoundedCornerShape(6.dp)
    val md = RoundedCornerShape(10.dp)
    val lg = RoundedCornerShape(14.dp)
    val xl = RoundedCornerShape(20.dp)
    val full = RoundedCornerShape(percent = 50)

    internal val material: Shapes = Shapes(
        extraSmall = sm,
        small = sm,
        medium = md,
        large = lg,
        extraLarge = xl,
    )
}
