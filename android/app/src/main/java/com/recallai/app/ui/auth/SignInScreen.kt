package com.recallai.app.ui.auth

import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recallai.app.R
import com.recallai.app.auth.AuthException
import com.recallai.app.ui.LocalContainer
import com.recallai.app.ui.components.MessageCard
import com.recallai.app.ui.components.PrimaryButton
import com.recallai.app.ui.components.RecallBackground
import com.recallai.app.ui.components.Tactile
import com.recallai.app.ui.components.Tone
import com.recallai.app.ui.components.appear
import com.recallai.app.ui.theme.LocalRecallPrefs
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import kotlinx.coroutines.launch

private enum class Mode { SIGN_IN, REGISTER, RESET }

/** Google "G" mark (official colours), used only on the "Continue with Google" button. */
private val GoogleG: ImageVector by lazy {
    ImageVector.Builder("google", 20.dp, 20.dp, 48f, 48f).apply {
        addPath(addPathNodes("M43.611 20.083H42V20H24v8h11.303c-1.649 4.657-6.08 8-11.303 8-6.627 0-12-5.373-12-12s5.373-12 12-12c3.059 0 5.842 1.154 7.961 3.039l5.657-5.657C34.046 6.053 29.268 4 24 4 12.955 4 4 12.955 4 24s8.955 20 20 20 20-8.955 20-20c0-1.341-.138-2.65-.389-3.917z"), fill = SolidColor(Color(0xFFFFC107)))
        addPath(addPathNodes("M6.306 14.691l6.571 4.819C14.655 15.108 18.961 12 24 12c3.059 0 5.842 1.154 7.961 3.039l5.657-5.657C34.046 6.053 29.268 4 24 4 16.318 4 9.656 8.337 6.306 14.691z"), fill = SolidColor(Color(0xFFFF3D00)))
        addPath(addPathNodes("M24 44c5.166 0 9.86-1.977 13.409-5.192l-6.19-5.238C29.211 35.091 26.715 36 24 36c-5.202 0-9.619-3.317-11.283-7.946l-6.522 5.025C9.505 39.556 16.227 44 24 44z"), fill = SolidColor(Color(0xFF4CAF50)))
        addPath(addPathNodes("M43.611 20.083H42V20H24v8h11.303c-.792 2.237-2.231 4.166-4.087 5.571l6.19 5.238C36.971 39.205 44 34 44 24c0-1.341-.138-2.65-.389-3.917z"), fill = SolidColor(Color(0xFF1976D2)))
    }.build()
}

private val EyeIcon = ImageVector.Builder("eye", 24.dp, 24.dp, 24f, 24f).apply {
    addPath(addPathNodes("M2.5 12s3.5-6.5 9.5-6.5 9.5 6.5 9.5 6.5-3.5 6.5-9.5 6.5S2.5 12 2.5 12z"), stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f)
    addPath(addPathNodes("M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z"), stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f)
}.build()

private val EyeOffIcon = ImageVector.Builder("eye_off", 24.dp, 24.dp, 24f, 24f).apply {
    addPath(addPathNodes("M2.5 12s3.5-6.5 9.5-6.5c1.6 0 3 .4 4.2 1M21.5 12s-1 1.9-2.9 3.6M12 18.5c-6 0-9.5-6.5-9.5-6.5"), stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f)
    addPath(addPathNodes("M4 4l16 16"), stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f)
}.build()

private fun errorText(k: AuthException.Kind) = when (k) {
    AuthException.Kind.INVALID_EMAIL -> R.string.auth_err_invalid_email
    AuthException.Kind.WRONG_CREDENTIALS -> R.string.auth_err_wrong
    AuthException.Kind.EMAIL_TAKEN -> R.string.auth_err_taken
    AuthException.Kind.WEAK_PASSWORD -> R.string.auth_err_weak
    AuthException.Kind.TOO_MANY -> R.string.auth_err_too_many
    AuthException.Kind.OFFLINE -> R.string.auth_err_offline
    AuthException.Kind.NO_GOOGLE_ACCOUNT -> R.string.auth_err_no_google
    AuthException.Kind.GOOGLE_NOT_SET_UP -> R.string.auth_err_google_setup
    AuthException.Kind.RECENT_LOGIN -> R.string.auth_err_recent
    AuthException.Kind.CANCELLED, AuthException.Kind.GENERIC -> R.string.auth_err_generic
}

/**
 * Sign in / create account / reset password. Layout after the "sign-in page" prompt: big light headline,
 * glassy rounded inputs, staggered fade-in, "Continue with Google". On tablets a brand panel sits on the right
 * (no made-up testimonials).
 */
@Composable
fun SignInScreen(openLegal: (String) -> Unit) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var mode by rememberSaveable { mutableStateOf(Mode.SIGN_IN) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    val resetSent = stringResource(R.string.auth_reset_sent)

    fun run(block: suspend () -> Unit) {
        if (busy) return
        focus.clearFocus()
        error = null; info = null; busy = true
        scope.launch {
            try { block() } catch (e: AuthException) { if (e.kind != AuthException.Kind.CANCELLED) error = errorText(e.kind) } finally { busy = false }
        }
    }

    fun submit() {
        when (mode) {
            Mode.SIGN_IN -> run { c.auth.signIn(email, password) }
            Mode.REGISTER -> if (password.length < 8) { error = R.string.auth_err_weak } else run { c.auth.register(email, password) }
            Mode.RESET -> run { c.auth.sendReset(email); info = resetSent }
        }
    }

    RecallBackground {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 840.dp
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().imePadding()
                            .padding(horizontal = 28.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().testTag("auth_form")) {
                            Brand(Modifier.appear(0))
                            Spacer(Modifier.height(28.dp))
                            AnimatedContent(mode, transitionSpec = { fadeIn(tween(220)) + slideInVertically(tween(280)) { it / 4 } togetherWith fadeOut(tween(90)) }, label = "authTitle") { m ->
                                Column {
                                    Title(m)
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        stringResource(when (m) { Mode.SIGN_IN -> R.string.auth_desc_signin; Mode.REGISTER -> R.string.auth_desc_register; Mode.RESET -> R.string.auth_desc_reset }),
                                        style = MaterialTheme.typography.bodyLarge, color = RecallColors.TextSecondary,
                                    )
                                }
                            }
                            Spacer(Modifier.height(26.dp))

                            FieldLabel(stringResource(R.string.auth_email), Modifier.appear(3))
                            GlassField(
                                email, { email = it.take(254) }, stringResource(R.string.auth_email_hint), Modifier.appear(3).testTag("auth_email"),
                                keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = if (mode == Mode.RESET) ImeAction.Done else ImeAction.Next),
                                actions = KeyboardActions(onDone = { submit() }),
                            )
                            AnimatedVisibility(mode != Mode.RESET) {
                                Column {
                                    Spacer(Modifier.height(16.dp))
                                    FieldLabel(stringResource(R.string.auth_password), Modifier.appear(4))
                                    var show by rememberSaveable { mutableStateOf(false) }
                                    GlassField(
                                        password, { password = it.take(128) },
                                        stringResource(if (mode == Mode.REGISTER) R.string.auth_password_new_hint else R.string.auth_password_hint),
                                        Modifier.appear(4).testTag("auth_password"),
                                        keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                                        actions = KeyboardActions(onDone = { submit() }),
                                        transformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailing = {
                                            IconButton({ show = !show }) {
                                                Icon(if (show) EyeOffIcon else EyeIcon, stringResource(if (show) R.string.auth_hide_password else R.string.auth_show_password), tint = RecallColors.TextSecondary, modifier = Modifier.size(20.dp))
                                            }
                                        },
                                    )
                                }
                            }
                            if (mode == Mode.SIGN_IN) {
                                Row(Modifier.fillMaxWidth().appear(5), horizontalArrangement = Arrangement.End) {
                                    LinkText(stringResource(R.string.auth_forgot)) { mode = Mode.RESET; error = null; info = null }
                                }
                            } else Spacer(Modifier.height(16.dp))

                            error?.let { MessageCard(stringResource(it), tone = Tone.WARN); Spacer(Modifier.height(12.dp)) }
                            info?.let { MessageCard(it, tone = Tone.SUCCESS); Spacer(Modifier.height(12.dp)) }

                            PrimaryButton(
                                stringResource(when (mode) { Mode.SIGN_IN -> R.string.auth_sign_in; Mode.REGISTER -> R.string.auth_register; Mode.RESET -> R.string.auth_send_reset }),
                                { submit() }, Modifier.appear(6).testTag("auth_submit"),
                                enabled = email.contains('@') && (mode == Mode.RESET || password.isNotEmpty()), loading = busy,
                            )

                            if (mode != Mode.RESET) {
                                Spacer(Modifier.height(22.dp))
                                Row(Modifier.appear(7), verticalAlignment = Alignment.CenterVertically) {
                                    HorizontalDivider(Modifier.weight(1f), color = RecallColors.Border)
                                    Text(stringResource(R.string.auth_or), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary, modifier = Modifier.padding(horizontal = 14.dp))
                                    HorizontalDivider(Modifier.weight(1f), color = RecallColors.Border)
                                }
                                Spacer(Modifier.height(18.dp))
                                Tactile(
                                    Modifier.appear(8).fillMaxWidth().heightIn(min = 54.dp).testTag("auth_google"), com.recallai.app.ui.components.RecallShapes.Button,
                                    face = RecallColors.Card, lip = RecallColors.BorderDark, border = RecallColors.BorderDark, depth = 4.dp, enabled = !busy,
                                    onClick = { (context as? Activity)?.let { a -> run { c.auth.signInWithGoogle(a) } } },
                                ) {
                                    Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(GoogleG, null, tint = Color.Unspecified, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(12.dp))
                                        Text(stringResource(R.string.auth_google), style = com.recallai.app.ui.components.buttonLabelStyle().copy(letterSpacing = 0.sp), color = RecallColors.Text)
                                    }
                                }
                            }

                            Spacer(Modifier.height(24.dp))
                            Row(Modifier.fillMaxWidth().appear(9), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                when (mode) {
                                    Mode.SIGN_IN -> {
                                        Text(stringResource(R.string.auth_new), style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary)
                                        LinkText(stringResource(R.string.auth_create)) { mode = Mode.REGISTER; error = null; info = null }
                                    }
                                    Mode.REGISTER -> {
                                        Text(stringResource(R.string.auth_have), style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary)
                                        LinkText(stringResource(R.string.auth_sign_in)) { mode = Mode.SIGN_IN; error = null; info = null }
                                    }
                                    Mode.RESET -> LinkText(stringResource(R.string.auth_back_to_signin)) { mode = Mode.SIGN_IN; error = null; info = null }
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                            LegalLine(openLegal, Modifier.appear(10))
                        }
                    }
                }
                if (wide) Hero(Modifier.weight(1f).fillMaxHeight().padding(16.dp))
            }
        }
    }
}

@Composable
private fun Brand(modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(Brush.linearGradient(listOf(RecallColors.Green, RecallColors.DeepGreen))), contentAlignment = Alignment.Center) {
            Icon(RecallIcons.Sparkle, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text("Recall", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = RecallColors.Text)
    }
}

@Composable
private fun Title(mode: Mode) {
    val text = when (mode) {
        Mode.SIGN_IN -> buildAnnotatedString {
            append(stringResource(R.string.auth_title_signin)); append(" ")
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = RecallColors.DeepGreen)) { append("Recall") }
        }
        Mode.REGISTER -> buildAnnotatedString {
            append(stringResource(R.string.auth_title_register)); append(" ")
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = RecallColors.DeepGreen)) { append("Recall") }
        }
        Mode.RESET -> buildAnnotatedString { append(stringResource(R.string.auth_title_reset)) }
    }
    Text(text, fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Light, letterSpacing = (-1).sp, color = RecallColors.Text)
}

@Composable
private fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = RecallColors.TextSecondary, modifier = modifier.padding(bottom = 6.dp, start = 2.dp))
}

/** Rounded "glass" input: faint fill, turns green-tinted with a green border while focused. */
@Composable
private fun GlassField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier,
    keyboard: KeyboardOptions,
    actions: KeyboardActions,
    transformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val reduced = LocalRecallPrefs.current.reducedMotion
    val border by animateColorAsState(if (focused) RecallColors.Green else RecallColors.BorderDark, tween(if (reduced) 0 else 180), label = "fieldBorder")
    val fill by animateColorAsState(if (focused) RecallColors.Card else RecallColors.Card, tween(if (reduced) 0 else 180), label = "fieldFill")
    val shape = RoundedCornerShape(16.dp)
    BasicTextField(
        value, onChange, modifier.fillMaxWidth(),
        singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = RecallColors.Text),
        keyboardOptions = keyboard, keyboardActions = actions, visualTransformation = transformation,
        interactionSource = interaction, cursorBrush = SolidColor(RecallColors.DeepGreen),
        decorationBox = { inner ->
            Row(Modifier.clip(shape).background(fill).border(2.dp, border, shape).heightIn(min = 56.dp).padding(start = 16.dp, end = if (trailing != null) 4.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = RecallColors.TextSecondary.copy(alpha = 0.65f))
                    inner()
                }
                trailing?.invoke()
            }
        },
    )
}

@Composable
private fun LinkText(text: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = RecallColors.GreenText, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LegalLine(openLegal: (String) -> Unit, modifier: Modifier) {
    val terms = stringResource(R.string.settings_terms)
    val privacy = stringResource(R.string.settings_privacy)
    val style = TextLinkStyles(SpanStyle(color = RecallColors.GreenText, fontWeight = FontWeight.SemiBold))
    val text = buildAnnotatedString {
        append(stringResource(R.string.auth_legal_prefix)); append(" ")
        withLink(LinkAnnotation.Clickable("terms", style) { openLegal("terms") }) { append(terms) }
        append(" · ")
        withLink(LinkAnnotation.Clickable("privacy", style) { openLegal("privacy") }) { append(privacy) }
    }
    Text(text, style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary, textAlign = TextAlign.Center, modifier = modifier.fillMaxWidth())
}

/** Tablet-only brand panel: what Recall does, in Recall's colours. */
@Composable
private fun Hero(modifier: Modifier) {
    val shape = RoundedCornerShape(32.dp)
    Box(
        modifier.clip(shape).background(Brush.linearGradient(listOf(RecallColors.SoftGreen, RecallColors.Background, RecallColors.SoftYellow))).border(1.dp, RecallColors.Border, shape).padding(40.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Icon(RecallIcons.Sparkle, null, tint = RecallColors.Yellow.copy(alpha = 0.55f), modifier = Modifier.align(Alignment.TopEnd).size(160.dp))
        Column(Modifier.appear(2)) {
            Text(stringResource(R.string.auth_hero_title), fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, color = RecallColors.Text)
            Spacer(Modifier.height(20.dp))
            listOf(R.string.auth_hero_1 to RecallIcons.Quiz, R.string.auth_hero_2 to RecallIcons.Teacher, R.string.auth_hero_3 to RecallIcons.Panic).forEach { (t, icon) ->
                Row(Modifier.padding(vertical = 6.dp).clip(CircleShape).background(RecallColors.Card.copy(alpha = 0.8f)).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = RecallColors.GreenText, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(t), style = MaterialTheme.typography.bodyMedium, color = RecallColors.Text)
                }
            }
        }
    }
}
