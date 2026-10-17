package app.ammusic.ui.account

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.ammusic.data.AccountStore
import app.ammusic.platform.BrowserLogin
import app.ammusic.platform.LoginCancelled
import app.ammusic.ui.components.AmIcon
import app.ammusic.ui.components.AmIcons
import app.ammusic.ui.components.AmText
import app.ammusic.ui.components.PillButton
import app.ammusic.ui.theme.AmTheme
import app.ammusic.youtube.Log
import app.ammusic.youtube.tr
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private enum class Step { Intro, Waiting, Saving, Failed }

@Composable
fun LoginDialog(account: AccountStore, onDone: (Boolean) -> Unit) {
    val colors = AmTheme.colors
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(Step.Intro) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.84f, stiffness = 520f)) }
    val start = {
        step = Step.Waiting
        error = null
        job = scope.launch {
            runCatching { BrowserLogin.signIn() }
                .onSuccess { session ->
                    step = Step.Saving
                    account.signIn(session)
                    onDone(true)
                }
                .onFailure { failure ->
                    if (failure is LoginCancelled) {
                        step = Step.Intro
                    } else {
                        Log.w("AmLogin", "connexion impossible", failure)
                        error = failure.message
                        step = Step.Failed
                    }
                }
        }
    }
    val cancel = {
        job?.cancel()
        onDone(false)
    }
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = 0.42f * appear.value.coerceIn(0f, 1f)) }
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .width(420.dp)
                .graphicsLayer {
                    alpha = appear.value.coerceIn(0f, 1f)
                    scaleX = 0.94f + 0.06f * appear.value
                    scaleY = scaleX
                }
                .shadow(36.dp, RoundedCornerShape(18.dp), ambientColor = Color(0x66000000), spotColor = Color(0x80000000))
                .clip(RoundedCornerShape(18.dp))
                .background(colors.surface)
                .border(0.5.dp, colors.hairline, RoundedCornerShape(18.dp))
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(colors.accent), contentAlignment = Alignment.Center) {
                AmIcon(AmIcons.User, tint = Color.White, size = 32.dp)
            }
            Spacer(Modifier.height(18.dp))
            AnimatedContent(step, transitionSpec = { fadeIn(spring(stiffness = 500f)) togetherWith fadeOut(spring(stiffness = 800f)) }, label = "login") { current ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AmText(
                        text = when (current) {
                            Step.Intro -> tr("Se connecter à YouTube Music", "Sign in to YouTube Music")
                            Step.Waiting -> tr("Connexion en cours…", "Signing in…")
                            Step.Saving -> tr("Presque fini…", "Almost done…")
                            Step.Failed -> tr("La connexion n'a pas abouti", "Sign-in didn't work")
                        },
                        style = AmTheme.type.section,
                        textAlign = TextAlign.Center,
                    )
                    AmText(
                        text = when (current) {
                            Step.Intro -> tr(
                                "Une petite fenêtre Microsoft Edge va s'ouvrir sur la page de connexion de Google. AM Music ne voit jamais votre mot de passe.",
                                "A small Microsoft Edge window will open on Google's sign-in page. AM Music never sees your password.",
                            )
                            Step.Waiting -> tr("Terminez la connexion dans la fenêtre qui s'est ouverte. Elle se fermera toute seule.", "Finish signing in in the window that opened. It will close by itself.")
                            Step.Saving -> tr("Récupération de votre bibliothèque.", "Getting your library.")
                            Step.Failed -> error ?: tr("Réessayez dans un instant.", "Try again in a moment.")
                        },
                        style = AmTheme.type.subhead,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    if (current == Step.Waiting || current == Step.Saving) Spinner(Modifier.padding(top = 18.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(tr("Annuler", "Cancel"), onClick = cancel, modifier = Modifier.weight(1f))
                if (step == Step.Intro || step == Step.Failed) {
                    PillButton(
                        text = if (step == Step.Failed) tr("Réessayer", "Try again") else tr("Continuer", "Continue"),
                        onClick = start,
                        filled = true,
                        enabled = BrowserLogin.browser != null,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (BrowserLogin.browser == null) {
                AmText(
                    tr("Microsoft Edge ou Google Chrome est nécessaire pour se connecter.", "Microsoft Edge or Google Chrome is needed to sign in."),
                    style = AmTheme.type.footnote,
                    color = colors.accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun Spinner(modifier: Modifier = Modifier) {
    val color = AmTheme.colors.accent
    val turn by rememberInfiniteTransition(label = "spinner").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "turn")
    Canvas(modifier.size(26.dp)) {
        drawArc(color, turn, 270f, false, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round))
    }
}
