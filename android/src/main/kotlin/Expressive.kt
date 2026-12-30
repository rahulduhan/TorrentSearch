package io.github.rahulduhan.torrentsearch

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Use public Material 3 APIs so the same components work on Android 10 and later.
@Composable
fun ExpressiveTheme(colors: ColorScheme, content: @Composable () -> Unit) {
    val type = Typography()
    MaterialTheme(
        colorScheme = colors,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(36.dp)
        ),
        typography = type.copy(
            headlineSmall = type.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
            titleLarge = type.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            labelLarge = type.labelLarge.copy(fontWeight = FontWeight.SemiBold)
        ),
        content = content
    )
}

@Composable
fun selectionShape(selected: Boolean): RoundedCornerShape {
    val radius by animateDpAsState(
        targetValue = if (selected) 11.dp else 24.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 480f),
        label = "Selection corners"
    )
    return RoundedCornerShape(radius)
}
