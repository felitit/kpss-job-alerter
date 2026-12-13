package com.kpss.balikesir.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kpss.balikesir.R
import com.kpss.balikesir.ui.theme.KpssEasing
import com.kpss.balikesir.ui.theme.LocalReducedMotion

val CardShape = RoundedCornerShape(20.dp)

@Composable
fun Modifier.pressScaleClickable(
    onClick: () -> Unit,
    onClickLabel: String? = null,
    role: Role = Role.Button,
    focusShape: Shape = CardShape
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val reduced = LocalReducedMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = if (reduced) snap<Float>() else tween<Float>(durationMillis = 150, easing = KpssEasing),
        label = "pressScale"
    )
    val focusRing = if (focused) {
        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, focusShape)
    } else {
        Modifier
    }
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(focusRing)
        .clickable(
            interactionSource = source,
            indication = null,
            onClickLabel = onClickLabel,
            role = role,
            onClick = onClick
        )
}

@Composable
fun screenContentPadding(top: Dp = 0.dp, bottom: Dp = 24.dp): PaddingValues {
    val bars = WindowInsets.safeDrawing.asPaddingValues()
    val direction = LocalLayoutDirection.current
    return PaddingValues(
        start = 20.dp + bars.calculateStartPadding(direction),
        top = top + bars.calculateTopPadding(),
        end = 20.dp + bars.calculateEndPadding(direction),
        bottom = bottom + bars.calculateBottomPadding()
    )
}

@Composable
fun SurfaceCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(24.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun FadeIn(index: Int, content: @Composable () -> Unit) {
    val reduced = LocalReducedMotion.current
    var shown by rememberSaveable { mutableStateOf(reduced) }
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = if (reduced) {
            snap<Float>()
        } else {
            tween<Float>(durationMillis = 260, delayMillis = minOf(index, 6) * 40, easing = KpssEasing)
        },
        label = "fadeIn"
    )
    LaunchedEffect(Unit) { shown = true }
    Box(modifier = Modifier.graphicsLayer { this.alpha = alpha }) {
        content()
    }
}

@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .pressScaleClickable(onClick = onClick, focusShape = CircleShape)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .heightIn(min = 56.dp)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .pressScaleClickable(onClick = onClick, focusShape = CircleShape)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun DeadlineChip(status: DeadlineStatus, modifier: Modifier = Modifier) {
    val color = if (status == DeadlineStatus.Expired) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.tertiary
    }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = status.label(),
            style = MaterialTheme.typography.labelMedium,
            color = color
        )
    }
}

@Composable
fun LoadingBlock(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.loading)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 64.dp)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun ScreenMessage(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            TextAction(text = actionLabel, onClick = onAction)
        }
    }
}

/** Hafif dokunsal geri bildirim (anahtar, onay, cip). */
@Composable
fun rememberTick(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return remember(haptics) { { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
}

@Composable
fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(start = 8.dp, top = 4.dp)
            .size(48.dp)
            .pressScaleClickable(onClick = onBack, focusShape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.back),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * Kaydirma kenari: icerik ust kenara kaydiginda arka plan renginden saydama inen 24 dp gecis.
 * [solidTop] > 0 ise (durum cubugu) gecisin ustune duz arka plan blogu eklenir. Dokunmalari gecirir.
 */
@Composable
fun ScrollEdgeFade(visible: Boolean, modifier: Modifier = Modifier, solidTop: Dp = 0.dp) {
    val reduced = LocalReducedMotion.current
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reduced) snap<Float>() else tween<Float>(durationMillis = 150, easing = KpssEasing),
        label = "edgeFade"
    )
    val bg = MaterialTheme.colorScheme.background
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha }
    ) {
        if (solidTop > 0.dp) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(solidTop)
                    .background(bg)
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(24.dp)
                .background(Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0f))))
        )
    }
}

/** iOS tarzi yuvarlak secim isareti: secili = dolu vurgu dairesi + beyaz tik, degil = ince gri halka. */
@Composable
fun SelectionCircle(selected: Boolean, modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    val progress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (reduced) snap<Float>() else tween<Float>(durationMillis = 150, easing = KpssEasing),
        label = "selectionCircle"
    )
    val accent = MaterialTheme.colorScheme.primary
    val ring = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier.size(24.dp)) {
        val ringWidth = 1.5.dp.toPx()
        val r = size.minDimension / 2f
        drawCircle(
            color = ring,
            radius = r - ringWidth / 2f,
            alpha = 1f - progress,
            style = Stroke(width = ringWidth)
        )
        drawCircle(color = accent, radius = r * (0.7f + 0.3f * progress), alpha = progress)
        val u = size.minDimension / 24f
        val tick = Path().apply {
            moveTo(6.8f * u, 12.4f * u)
            lineTo(10.4f * u, 16f * u)
            lineTo(17.2f * u, 8.6f * u)
        }
        drawPath(
            path = tick,
            color = Color.White,
            alpha = progress,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/** Tema renkleriyle sadelestirilmis anahtar; dokunmayi ust satir yonetir (onCheckedChange = null). */
@Composable
fun IosSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Switch(
        checked = checked,
        onCheckedChange = null,
        modifier = modifier,
        thumbContent = {},
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = scheme.primary,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = scheme.onSurfaceVariant.copy(alpha = 0.65f),
            uncheckedBorderColor = Color.Transparent
        )
    )
}

@Composable
fun PillTextField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    imeAction: ImeAction,
    modifier: Modifier = Modifier,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    onAction: (() -> Unit)? = null
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = capitalization, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onDone = { onAction?.invoke() },
            onSearch = { onAction?.invoke() }
        ),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(CircleShape)
                    .background(containerColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                inner()
            }
        }
    )
}
