package nl.streamcore

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Artwork is the light source: one near-black stage in every system mode, with the logo's cyan and violet as accents. */
private val cinematicColors=darkColorScheme(
    primary=Color(0xFF5BDDF0),onPrimary=Color(0xFF00222A),primaryContainer=Color(0xFF123A46),onPrimaryContainer=Color(0xFFC4F5FF),
    secondary=Color(0xFFB9A8FF),onSecondary=Color(0xFF1E1147),secondaryContainer=Color(0xFF2D2459),onSecondaryContainer=Color(0xFFE6DEFF),
    tertiary=Color(0xFFE59BFF),onTertiary=Color(0xFF3C0B52),
    background=Color(0xFF08080C),onBackground=Color(0xFFF4F4F7),surface=Color(0xFF08080C),onSurface=Color(0xFFF4F4F7),
    surfaceVariant=Color(0xFF22222B),onSurfaceVariant=Color(0xFFB9B9C6),surfaceTint=Color(0xFF08080C),
    surfaceContainerLowest=Color(0xFF050508),surfaceContainerLow=Color(0xFF101015),surfaceContainer=Color(0xFF15151B),
    surfaceContainerHigh=Color(0xFF1B1B23),surfaceContainerHighest=Color(0xFF1F1F28),
    outline=Color(0xFF55555F),outlineVariant=Color(0xFF2C2C36))
private val cinematicType=Typography().run{copy(
    displaySmall=displaySmall.copy(fontWeight=FontWeight.Black,letterSpacing=(-1).sp),
    headlineLarge=headlineLarge.copy(fontWeight=FontWeight.Black,letterSpacing=(-.8).sp),
    headlineMedium=headlineMedium.copy(fontWeight=FontWeight.Black,letterSpacing=(-.6).sp),
    headlineSmall=headlineSmall.copy(fontWeight=FontWeight.ExtraBold,letterSpacing=(-.4).sp),
    titleLarge=titleLarge.copy(fontWeight=FontWeight.Bold,letterSpacing=(-.3).sp),
    titleMedium=titleMedium.copy(fontWeight=FontWeight.Bold,letterSpacing=0.sp))}
private val cinematicShapes=Shapes(extraSmall=RoundedCornerShape(4.dp),small=RoundedCornerShape(6.dp),medium=RoundedCornerShape(8.dp),
    large=RoundedCornerShape(14.dp),extraLarge=RoundedCornerShape(20.dp))

@Composable fun StreamTheme(content:@Composable ()->Unit)=
    MaterialTheme(colorScheme=cinematicColors,typography=cinematicType,shapes=cinematicShapes,content=content)
