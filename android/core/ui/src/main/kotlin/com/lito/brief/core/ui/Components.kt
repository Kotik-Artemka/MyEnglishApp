package com.lito.brief.core.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val BriefShape = RoundedCornerShape(3.dp)

/** Flat Metro panel with a very light top highlight, matching the web cards. */
fun Modifier.briefPanel(
    shape: RoundedCornerShape = BriefShape,
    borderColor: Color = BriefColors.line2,
    surface: Color = BriefColors.surface,
): Modifier = this
    .clip(shape)
    .background(surface, shape)
    .background(
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.045f),
            0.34f to Color.Transparent,
            1f to Color.Transparent,
        ),
        shape,
    )
    .border(1.dp, borderColor, shape)

fun Modifier.briefRaised(shape: RoundedCornerShape = BriefShape): Modifier = this
    .briefPanel(shape = shape)
    .background(
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.055f),
            0.48f to Color.Transparent,
        ),
        shape,
    )

@Composable
fun BriefIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    size: Int = 40,
) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(shape)
            .background(
                if (active) BriefColors.accentSoft else BriefColors.surface2,
                shape,
            )
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.055f),
                    0.5f to Color.Transparent,
                ),
                shape,
            )
            .border(
                1.dp,
                if (active) BriefColors.accentStrong else BriefColors.line2,
                shape,
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (active) BriefColors.accent else if (enabled) BriefColors.muted else BriefColors.dim,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun BriefTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(BriefColors.bg.copy(alpha = 0.96f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                BriefIconButton(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Назад",
                    onClick = onBack,
                )
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = BriefColors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(BriefColors.line2.copy(alpha = 0.7f)),
        )
    }
}

@Composable
fun BriefPivotTabs(
    tabs: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(tabs, key = { it.first }) { (key, label) ->
            PivotTab(
                label = label,
                selected = key == selected,
                onClick = { onSelect(key) },
            )
        }
    }
}

@Composable
private fun PivotTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(3.dp)
    Column(
        modifier = Modifier
            .clip(shape)
            .background(
                if (selected) {
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.10f),
                            Color.White.copy(alpha = 0.025f),
                        ),
                    )
                } else {
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                },
                shape,
            )
            .border(
                1.dp,
                if (selected) BriefColors.accentStrong else Color.Transparent,
                shape,
            )
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelLarge,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) BriefColors.text else BriefColors.muted,
            maxLines = 1,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (selected) BriefColors.accent else Color.Transparent),
        )
    }
}

@Composable
fun BriefCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .briefPanel()
            .padding(contentPadding),
    ) {
        content()
    }
}

@Composable
fun BriefButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    accent: Boolean = true,
) {
    val shape = RoundedCornerShape(3.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(
                if (accent) BriefColors.accentSoft else BriefColors.surface2,
                shape,
            )
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.055f),
                    0.5f to Color.Transparent,
                ),
                shape,
            )
            .border(
                1.dp,
                if (accent) BriefColors.accentStrong else BriefColors.line2,
                shape,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (enabled) BriefColors.accent else BriefColors.dim,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) BriefColors.text else BriefColors.dim,
            maxLines = 1,
        )
    }
}

@Composable
fun BriefTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val shape = RoundedCornerShape(3.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(BriefColors.bg2, shape)
            .border(1.dp, BriefColors.line2, shape)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        textStyle = TextStyle(
            color = BriefColors.text,
            fontSize = 14.sp,
            fontFamily = FontFamily.SansSerif,
        ),
        cursorBrush = SolidColor(BriefColors.accent),
        singleLine = singleLine,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) {
                    Text(
                        placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = BriefColors.dim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            }
        },
    )
}

@Composable
fun BriefBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier
            .clip(RoundedCornerShape(2.dp))
            .background(BriefColors.accentSoft)
            .border(1.dp, BriefColors.accentStrong, RoundedCornerShape(2.dp))
            .padding(horizontal = 7.dp, vertical = 1.dp),
        style = MaterialTheme.typography.labelSmall,
        color = BriefColors.accent,
        maxLines = 1,
    )
}

@Composable
fun BriefTag(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(BriefColors.bg2)
            .border(1.dp, BriefColors.line, RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Normal,
        color = BriefColors.muted,
        maxLines = 1,
    )
}

@Composable
fun BriefDivider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(BriefColors.line),
    )
}

@Composable
fun BriefEmpty(
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            Icons.Outlined.Inbox,
            contentDescription = null,
            tint = BriefColors.dim,
            modifier = Modifier.size(30.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = BriefColors.muted,
        )
        if (actionLabel != null && onAction != null) {
            BriefButton(text = actionLabel, onClick = onAction, modifier = Modifier.width(220.dp))
        }
    }
}

@Composable
fun BriefSkeletonCard(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton-alpha",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .briefPanel()
            .alpha(alpha),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .background(BriefColors.surface2),
        )
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            SkeletonLine(0.3f)
            SkeletonLine(0.9f)
            SkeletonLine(0.7f)
        }
    }
}

@Composable
private fun SkeletonLine(fraction: Float) {
    Box(
        Modifier
            .fillMaxWidth(fraction)
            .height(11.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(BriefColors.surface2),
    )
}

/**
 * Word-tappable paragraph text. Keeps the web behavior: every Latin word is a tap target.
 */
@Composable
fun ClickableWordText(
    text: String,
    onWord: (String) -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    val annotated = remember(text) {
        val wordPattern = Regex("[A-Za-z][A-Za-z'’\\-]{1,}")
        buildAnnotatedString {
            var cursor = 0
            wordPattern.findAll(text).forEach { match ->
                append(text.substring(cursor, match.range.first))
                pushStringAnnotation("word", match.value)
                withStyle(SpanStyle(color = Color.Unspecified)) {
                    append(match.value)
                }
                pop()
                cursor = match.range.last + 1
            }
            append(text.substring(cursor))
        }
    }
    ClickableText(
        text = annotated,
        modifier = modifier,
        style = style,
        onClick = { offset ->
            annotated.getStringAnnotations("word", offset, offset)
                .firstOrNull()
                ?.let { onWord(it.item) }
        },
    )
}

@Composable
fun BriefSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        color = BriefColors.dim,
    )
}
