package ir.ganjineh.app.core.designsystem.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object GanjinehShapes {
    val Sm = RoundedCornerShape(10.dp)
    val Default = RoundedCornerShape(12.dp)
    val Md = RoundedCornerShape(14.dp)
    val Lg = RoundedCornerShape(20.dp)
    val Xl = RoundedCornerShape(24.dp)
    val Sheet = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    val Full = CircleShape
}

val GanjinehMaterialShapes = Shapes(
    extraSmall = GanjinehShapes.Sm,
    small = GanjinehShapes.Default,
    medium = GanjinehShapes.Md,
    large = GanjinehShapes.Lg,
    extraLarge = GanjinehShapes.Xl,
)
