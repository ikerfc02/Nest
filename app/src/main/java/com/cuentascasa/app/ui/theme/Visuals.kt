package com.cuentascasa.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cuentascasa.app.data.Category
import com.cuentascasa.app.data.CategoryEntity
import com.cuentascasa.app.data.TransactionType

/** Pastel palette choices offered when creating or editing a category. */
val CategoryPalette: List<Long> = listOf(
    0xFFB79CEDL, // Purple
    0xFFF4A28CL, // Salmon
    0xFFE9C46AL, // Mustard
    0xFF8FBF9FL, // Sage
    0xFF8CC5E8L, // Sky
    0xFFB9A6E8L, // Lilac
    0xFFE7977CL, // Terracotta
    0xFF9DD0C9L, // Mint
    0xFFE5A4B4L, // Rose
    0xFFD8BE98L, // Sand
    0xFFB5ACA3L, // Stone
)

/** Localized display name of a [CategoryEntity]. Uses [CategoryEntity.customName] if set. */
@Composable
fun categoryLabel(category: CategoryEntity): String {
    val custom = category.customName?.trim()
    if (!custom.isNullOrEmpty()) return custom
    val builtIn = Category.byKey(category.builtInKey)
    return if (builtIn != null) stringResource(builtIn.labelRes) else ""
}

/** Envelope / badge color of a [CategoryEntity]. */
val CategoryEntity.color: Color
    get() = Color(colorHex)

/** Sage for income, salmon for expense. */
val TransactionType.color: Color
    get() = if (this == TransactionType.INCOME) AppColors.Sage else AppColors.Salmon

/** Subtle 1dp horizontal divider. */
@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(AppColors.Divider))
}

/**
 * Pastel envelope card with a subtle triangular paper flap at the top.
 * Designed for dark-ink text ([AppColors.EnvelopeInk]) on top of [backgroundColor].
 */
@Composable
fun EnvelopeSurface(
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    flapHeight: Dp = 18.dp,
    topCorner: Dp = 8.dp,
    bottomCorner: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(
        topStart = topCorner,
        topEnd = topCorner,
        bottomStart = bottomCorner,
        bottomEnd = bottomCorner,
    )
    Box(modifier.clip(shape).background(backgroundColor)) {
        Canvas(Modifier.fillMaxWidth().height(flapHeight)) {
            val flap = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width / 2f, size.height)
                close()
            }
            drawPath(flap, color = Color.Black.copy(alpha = 0.13f))
        }
        Column(Modifier.fillMaxWidth().padding(top = flapHeight + 4.dp, start = 14.dp, end = 14.dp, bottom = 14.dp)) {
            content()
        }
    }
}

/**
 * Progress bar used inside the master envelope, showing the spent ratio [progress]
 * against the vertical white marker [dayMarker] representing today's progress in the month.
 */
@Composable
fun EnvelopeProgressTrack(
    progress: Float,
    dayMarker: Float,
    modifier: Modifier = Modifier,
) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    val clampedMarker = dayMarker.coerceIn(0.02f, 0.98f)
    Canvas(modifier.fillMaxWidth().height(18.dp)) {
        val barTop = 4.dp.toPx()
        val barHeight = 10.dp.toPx()
        val radius = 5.dp.toPx()
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.18f),
            topLeft = Offset(0f, barTop),
            size = androidx.compose.ui.geometry.Size(size.width, barHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
        )
        if (clampedProgress > 0f) {
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.65f),
                topLeft = Offset(0f, barTop),
                size = androidx.compose.ui.geometry.Size(size.width * clampedProgress, barHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
            )
        }
        val markerX = size.width * clampedMarker
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(markerX - 1.5.dp.toPx(), 0f),
            size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
        )
    }
}

/**
 * Strip of [daysInMonth] tiny vertical bars showing elapsed days, [todayDay] (if in this month),
 * and a salmon dot at the bottom of days that had at least one expense.
 */
@Composable
fun MonthDayStrip(
    daysInMonth: Int,
    todayDay: Int?,
    spentDays: Set<Int>,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (day in 1..daysInMonth) {
            val isToday = todayDay != null && day == todayDay
            val isPast = todayDay == null || day < todayDay
            val bg = when {
                isToday -> AppColors.Purple
                isPast -> Color(0xFF423C4A)
                else -> AppColors.Surface
            }
            Box(
                Modifier.weight(1f).height(22.dp).clip(RoundedCornerShape(3.dp)).background(bg),
                contentAlignment = Alignment.BottomCenter,
            ) {
                if (day in spentDays) {
                    Box(
                        Modifier.padding(bottom = 3.dp).size(width = 6.dp, height = 3.dp)
                            .clip(CircleShape)
                            .background(if (isToday) AppColors.EnvelopeInk else AppColors.Salmon),
                    )
                }
            }
        }
    }
}

/** Rounded primary button matching the "Sobres" look. */
@Composable
fun Button(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    androidx.compose.material3.Button(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        content = content,
    )
}

/** Rounded outlined button matching the "Sobres" look. */
@Composable
fun OutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    androidx.compose.material3.OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, AppColors.Muted.copy(alpha = 0.5f)),
        content = content,
    )
}

/** Small rounded color dot used in transaction and recurring rows. */
@Composable
fun CategoryDot(category: CategoryEntity?, size: Dp = 10.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(category?.color ?: AppColors.Muted))
}
