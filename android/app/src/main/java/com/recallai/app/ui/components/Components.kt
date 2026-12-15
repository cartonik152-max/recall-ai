package com.recallai.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recallai.app.R
import com.recallai.app.ui.theme.LocalRecallPrefs
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * One family of corners for everything tappable, Duolingo-style: chunky rounded rectangles, never
 * pills. Buttons and answer tiles 16 dp, chips and icon buttons 14 dp, cards 20 dp.
 */
object RecallShapes {
    val Button = RoundedCornerShape(16.dp)
    val Chip = RoundedCornerShape(14.dp)
    val Card = RoundedCornerShape(20.dp)
    val Small = RoundedCornerShape(10.dp)
}

/** Button label: bold, uppercase, slightly spaced. */
@Composable
fun buttonLabelStyle() = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)

/**
 * Uppercase button text that screen readers (and tests) still see in normal case, so TalkBack says
 * "Dalej" rather than spelling out "DALEJ".
 */
@Composable
fun ButtonLabel(text: String, color: Color, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = buttonLabelStyle(), maxLines: Int = Int.MAX_VALUE) {
    Text(
        text.uppercase(), style = style, color = color, textAlign = TextAlign.Center, maxLines = maxLines,
        modifier = modifier.clearAndSetSemantics { this.text = androidx.compose.ui.text.AnnotatedString(text) },
    )
}

/* ------------------------------------------------------------------ feedback */

/** Subtle haptics that respect the user's setting. */
@Composable
fun rememberHaptics(): (strong: Boolean) -> Unit {
    val haptic = LocalHapticFeedback.current
    val enabled = LocalRecallPrefs.current.haptics
    return remember(haptic, enabled) {
        { strong: Boolean ->
            if (enabled) haptic.performHapticFeedback(if (strong) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
        }
    }
}

/* ------------------------------------------------------------------ surfaces */

/** Flat warm paper canvas. (The accent parameter is kept for older call sites and no longer draws shapes.) */
@Composable
fun RecallBackground(modifier: Modifier = Modifier, @Suppress("UNUSED_PARAMETER") accent: Color = RecallColors.SoftYellow, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(RecallColors.Background), content = content)
}

/** Soft press feedback for flat surfaces: shrinks a touch while pressed. */
@Composable
fun Modifier.pressScale(interaction: MutableInteractionSource, enabled: Boolean = true): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalRecallPrefs.current.reducedMotion
    val k by animateFloatAsState(if (pressed && enabled && !reduced) 0.975f else 1f, tween(110), label = "press")
    return this.scale(k)
}

@Composable
fun RecallCard(
    modifier: Modifier = Modifier,
    color: Color = RecallColors.Card,
    borderColor: Color = Color.Transparent,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RecallShapes.Card
    val white = color == RecallColors.Card
    val edge = if (borderColor != Color.Transparent) borderColor else if (white) RecallColors.Border else null
    if (onClick != null) {
        // Tappable cards get the same 3D lip as buttons, so they read as "pressable".
        Tactile(
            modifier, shape, face = color, lip = if (white) RecallColors.BorderDark else darken(color, 0.3f),
            border = edge, borderWidth = 2.dp, depth = 4.dp, onClick = onClick, onClickLabel = onClickLabel,
            contentAlignment = Alignment.TopStart,
        ) { Column(Modifier.padding(padding), content = content) }
        return
    }
    Column(
        modifier
            .clip(shape)
            .background(color)
            .then(if (edge != null) Modifier.border(2.dp, edge, shape) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** Darker shade of a colour, used for the 3D "lip" under tappable elements. */
fun darken(c: Color, amount: Float = 0.22f): Color = lerp(c, Color(0xFF3A3A2E), amount)

/**
 * Tactile 3D surface: a coloured face sitting on a darker lip. Pressing sinks the face onto the lip,
 * like a physical key. Used for every tappable element so "what can I tap" is obvious at a glance.
 */
@Composable
fun Tactile(
    modifier: Modifier,
    shape: Shape,
    face: Color,
    lip: Color,
    border: Color? = null,
    borderWidth: Dp = 2.dp,
    depth: Dp = 4.dp,
    enabled: Boolean = true,
    onClick: (() -> Unit)?,
    onClickLabel: String? = null,
    role: Role = Role.Button,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalRecallPrefs.current.reducedMotion
    val active = enabled && onClick != null
    val sink by animateDpAsState(if (pressed && active) depth * 0.85f else 0.dp, tween(if (reduced) 0 else 70), label = "sink")
    Box(modifier, propagateMinConstraints = true) {
        // Lip (+ a small soft shadow under it)
        Box(
            Modifier.matchParentSize().padding(top = depth)
                .clip(shape).background(lip),
        )
        // Face
        Box(
            Modifier
                .padding(bottom = depth)
                .offset { IntOffset(0, sink.roundToPx()) }
                .clip(shape)
                .background(face)
                .then(if (border != null) Modifier.border(borderWidth, border, shape) else Modifier)
                .then(
                    if (onClick != null) Modifier.clickable(interaction, androidx.compose.material3.ripple(), enabled = enabled, onClickLabel = onClickLabel, role = role, onClick = onClick)
                    else Modifier,
                ),
            contentAlignment = contentAlignment,
            content = content,
        )
    }
}

/** Bottom action area: compact, centred, capped at 380 dp. */
fun Modifier.bottomBar(): Modifier = this
    .fillMaxWidth()
    .wrapContentWidth(Alignment.CenterHorizontally)
    .widthIn(max = 380.dp)
    .fillMaxWidth()
    .navigationBarsPadding()

/** Constrains content width on tablets so lines stay readable. */
@Composable
fun ContentColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(modifier.widthIn(max = 560.dp).fillMaxWidth(), content = content)
    }
}

/* ------------------------------------------------------------------ buttons */

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    color: Color = RecallColors.DeepGreen,
    contentColor: Color = Color.White,
) {
    val haptics = rememberHaptics()
    val active = enabled && !loading
    // Disabled = flat grey key, like Duolingo: clearly "not yet", not a faded version of the colour.
    val face = if (active || loading) color else RecallColors.Secondary
    val fg = if (active || loading) contentColor else RecallColors.TextSecondary.copy(alpha = 0.75f)
    Tactile(
        modifier.fillMaxWidth().heightIn(min = 54.dp), RecallShapes.Button,
        face = face, lip = if (active || loading) darken(color, 0.32f) else RecallColors.BorderDark,
        depth = 4.dp, enabled = active, onClick = { haptics(false); onClick() },
    ) {
        Box(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(20.dp), color = fg, strokeWidth = 2.5.dp)
            } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
                ButtonLabel(text, fg)
            }
        }
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val haptics = rememberHaptics()
    val fg = if (enabled) RecallColors.GreenText else RecallColors.TextSecondary
    Tactile(
        modifier.fillMaxWidth().heightIn(min = 54.dp), RecallShapes.Button,
        face = RecallColors.Card, lip = RecallColors.BorderDark, border = RecallColors.BorderDark,
        depth = 4.dp, enabled = enabled, onClick = { haptics(false); onClick() },
    ) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
            ButtonLabel(text, fg)
        }
    }
}

@Composable
fun RoundIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = RecallColors.Text, background: Color = RecallColors.Card) {
    val white = background == RecallColors.Card
    Tactile(
        modifier.size(44.dp), RecallShapes.Chip, face = background,
        lip = if (white) RecallColors.BorderDark else darken(background, 0.3f),
        border = if (white) RecallColors.BorderDark else null, depth = 3.dp,
        onClick = onClick, onClickLabel = contentDescription,
    ) { Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(20.dp)) }
}

/* ------------------------------------------------------------------ headers */

/**
 * Screen title. Top-level tabs (no back button) get a large serif title, like the reference designs;
 * pushed screens get a back button and a smaller title on one row.
 */
@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)? = null, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    if (onBack == null) {
        Row(
            modifier.fillMaxWidth().statusBarsPadding().padding(start = 22.dp, end = 18.dp, top = 18.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title, style = MaterialTheme.typography.headlineLarge, color = RecallColors.Text,
                modifier = Modifier.weight(1f).semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            trailing?.invoke()
        }
        return
    }
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIconButton(RecallIcons.Back, stringResource(R.string.action_back), onBack)
        Spacer(Modifier.width(12.dp))
        Text(
            title, style = MaterialTheme.typography.headlineSmall, color = RecallColors.Text,
            modifier = Modifier.weight(1f).semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        trailing?.invoke()
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = RecallColors.Text, modifier = modifier.padding(top = 8.dp, bottom = 10.dp).semantics { heading() })
}

/* ------------------------------------------------------------------ inputs */

@Composable
fun SelectChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, badge: String? = null) {
    val haptics = rememberHaptics()
    val face by animateColorAsState(if (selected) RecallColors.SoftGreen else RecallColors.Card, tween(140), label = "chipFace")
    val edge by animateColorAsState(if (selected) RecallColors.Green else RecallColors.BorderDark, tween(140), label = "chipEdge")
    val fg = if (selected) RecallColors.GreenText else RecallColors.Text
    Tactile(
        modifier.heightIn(min = 44.dp).semantics { stateDescription = if (selected) "selected" else "not selected" },
        RecallShapes.Chip, face = face, lip = edge, border = edge, depth = 3.dp,
        onClick = { haptics(false); onClick() }, role = Role.RadioButton, contentAlignment = Alignment.CenterStart,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, Modifier.size(16.dp), tint = if (selected) RecallColors.GreenText else RecallColors.TextSecondary); Spacer(Modifier.width(6.dp)) }
            Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = fg)
            if (badge != null) { Spacer(Modifier.width(6.dp)); Badge(badge) }
        }
    }
}

@Composable
fun <T> ChoiceRow(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> SelectChip(label(o), o == selected, { onSelect(o) }) }
    }
}

@Composable
fun RecallTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLength: Int = 200,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.take(maxLength)) },
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it, color = RecallColors.TextSecondary.copy(alpha = 0.7f)) } },
        singleLine = singleLine,
        minLines = minLines,
        modifier = modifier.fillMaxWidth(),
        shape = RecallShapes.Button,
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = RecallColors.Green,
            unfocusedBorderColor = RecallColors.BorderDark,
            focusedContainerColor = RecallColors.Card,
            unfocusedContainerColor = RecallColors.Card,
            focusedLabelColor = RecallColors.GreenText,
            cursorColor = RecallColors.DeepGreen,
        ),
    )
}

@Composable
fun Badge(text: String, color: Color = RecallColors.SoftYellow, textColor: Color = RecallColors.YellowText) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, color = textColor,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/* ------------------------------------------------------------------ states */

/** Loading with rotating, honest status lines ("Writing…", "Double-checking…"). */
@Composable
fun LoadingPane(messages: List<String>, modifier: Modifier = Modifier) {
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(messages) { while (true) { delay(3200); index = (index + 1) % messages.size.coerceAtLeast(1) } }
    val reduced = LocalRecallPrefs.current.reducedMotion
    val t = rememberInfiniteTransition(label = "loading")
    val pulse by t.animateFloat(0.85f, 1.05f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    Column(modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(96.dp).scale(if (reduced) 1f else pulse).clip(CircleShape).background(RecallColors.SoftGreen), contentAlignment = Alignment.Center) {
            Icon(RecallIcons.Sparkle, null, tint = RecallColors.DeepGreen, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(24.dp))
        AnimatedContent(messages.getOrElse(index) { "" }, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) }, label = "msg") { m ->
            Text(m, style = MaterialTheme.typography.titleMedium, color = RecallColors.Text, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun MessageCard(text: String, modifier: Modifier = Modifier, tone: Tone = Tone.INFO, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    val (bg, fg) = when (tone) {
        Tone.INFO -> RecallColors.Secondary to RecallColors.TextSecondary
        Tone.WARN -> RecallColors.SoftYellow to RecallColors.YellowText
        Tone.ERROR -> RecallColors.SoftCoral to RecallColors.CoralText
        Tone.SUCCESS -> RecallColors.SoftGreen to RecallColors.GreenText
    }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bg).padding(14.dp)) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = fg)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(8.dp))
            Text(actionLabel, style = MaterialTheme.typography.labelLarge, color = fg, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onAction).padding(vertical = 6.dp))
        }
    }
}

enum class Tone { INFO, WARN, ERROR, SUCCESS }

@Composable
fun EmptyState(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(RecallColors.SoftYellow), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = RecallColors.YellowText, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = RecallColors.TextSecondary, textAlign = TextAlign.Center)
    }
}

/* ------------------------------------------------------------------ progress & charts */

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, color: Color = RecallColors.Green, track: Color = RecallColors.Secondary, height: Dp = 8.dp) {
    val reduced = LocalRecallPrefs.current.reducedMotion
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), if (reduced) tween(0) else tween(500), label = "bar")
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = CornerRadius(size.height / 2, size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        if (f > 0f) {
            val w = (size.width * f).coerceAtLeast(size.height)
            drawRoundRect(color, size = Size(w, size.height), cornerRadius = r)
            // Amber tip marks "you are here", like the reference study app.
            if (f < 1f) drawRoundRect(RecallColors.Yellow, topLeft = Offset((w - size.height * 1.6f).coerceAtLeast(0f), 0f), size = Size(size.height * 1.6f, size.height), cornerRadius = r)
        }
    }
}

/** Animated score ring for results. */
@Composable
fun ScoreRing(fraction: Float, centerText: String, modifier: Modifier = Modifier, size: Dp = 150.dp) {
    val reduced = LocalRecallPrefs.current.reducedMotion
    val anim = remember { Animatable(if (reduced) fraction else 0f) }
    LaunchedEffect(fraction) { if (!reduced) anim.animateTo(fraction, tween(1100, easing = FastOutSlowInEasing)) else anim.snapTo(fraction) }
    Box(modifier.size(size).semantics { contentDescription = centerText }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(RecallColors.Secondary, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            drawArc(
                Brush.sweepGradient(listOf(RecallColors.Green, RecallColors.DeepGreen, RecallColors.Green)),
                -90f, 360f * anim.value, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Text(centerText, style = MaterialTheme.typography.headlineMedium, color = RecallColors.Text)
    }
}

/** A small celebratory burst. Skipped entirely when motion is reduced. */
@Composable
fun Celebration(trigger: Boolean, modifier: Modifier = Modifier) {
    val reduced = LocalRecallPrefs.current.reducedMotion
    if (reduced || !trigger) return
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }
    val particles = remember {
        List(26) { Triple(Random.nextFloat() * 2f * PI.toFloat(), 0.5f + Random.nextFloat() * 0.5f, listOf(RecallColors.Yellow, RecallColors.Green, RecallColors.Coral, RecallColors.DeepGreen)[it % 4]) }
    }
    Canvas(modifier.fillMaxSize()) {
        val p = progress.value
        if (p >= 1f) return@Canvas
        val c = Offset(size.width / 2, size.height * 0.28f)
        val maxR = size.minDimension * 0.55f
        particles.forEach { (angle, speed, color) ->
            val r = maxR * speed * p
            val pos = Offset(c.x + cos(angle) * r, c.y + sin(angle) * r + 120f * p * p)
            drawCircle(color.copy(alpha = 1f - p), radius = 5.dp.toPx() * (1f - p * 0.4f), center = pos)
        }
    }
}

/** Minimal rounded bar chart (e.g. minutes per day this week). */
@Composable
fun BarChart(values: List<Float>, labels: List<String>, modifier: Modifier = Modifier, highlightLast: Boolean = true, description: String = "") {
    val max = (values.maxOrNull() ?: 0f).coerceAtLeast(1f)
    Column(modifier.semantics { contentDescription = description }) {
        Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            values.forEachIndexed { i, v ->
                val frac = v / max
                Box(Modifier.weight(1f).padding(horizontal = 5.dp).fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.fillMaxWidth().height((110 * frac).dp.coerceAtLeast(4.dp)).clip(RoundedCornerShape(8.dp))
                            .background(if (highlightLast && i == values.lastIndex) RecallColors.Yellow else if (v > 0) RecallColors.Green else RecallColors.Secondary),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = RecallColors.TextSecondary, modifier = Modifier.weight(1f), textAlign = TextAlign.Center) }
        }
    }
}

/* ------------------------------------------------------------------ misc */

@Composable
fun IconBubble(icon: ImageVector, bg: Color, fg: Color, size: Dp = 40.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
fun DisclosureBanner(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(RecallColors.Secondary).border(BorderStroke(1.dp, RecallColors.Border), RoundedCornerShape(14.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(RecallIcons.Shield, null, tint = RecallColors.GreenText, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
    }
}

/** Number tile. With a strong [bg] (teal, ink, orange) it becomes a solid colour tile with white text. */
@Composable
fun StatTile(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier, bg: Color = RecallColors.SoftGreen, fg: Color = RecallColors.GreenText) {
    val solid = bg == RecallColors.DeepGreen || bg == RecallColors.Ink || bg == RecallColors.Orange || bg == RecallColors.Green
    RecallCard(modifier, color = if (solid) bg else RecallColors.Card, padding = 14.dp) {
        Icon(icon, null, tint = if (solid) Color.White.copy(alpha = 0.85f) else fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(10.dp))
        Text(value, style = MaterialTheme.typography.headlineMedium, color = if (solid) Color.White else RecallColors.Text, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (solid) Color.White.copy(alpha = 0.85f) else RecallColors.TextSecondary, maxLines = 2)
    }
}
