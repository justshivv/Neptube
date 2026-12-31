package app.neptube.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.neptube.data.google.GoogleAccount
import app.neptube.ui.components.PrimaryButton
import app.neptube.ui.components.QuietButton
import app.neptube.ui.glass.GlassIconButton
import app.neptube.ui.theme.NeptubeTheme
import app.neptube.ui.theme.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SignInStage {
    /** Google's page is on screen. */
    data object Form : SignInStage

    /** The session came back and is being stored. */
    data object Finishing : SignInStage
    data object Done : SignInStage
    data class Failed(val message: String) : SignInStage
}

class SignInViewModel(private val google: GoogleAccount) : ViewModel() {
    private val _stage = MutableStateFlow<SignInStage>(SignInStage.Form)
    val stage: StateFlow<SignInStage> = _stage.asStateFlow()

    fun onSession(cookies: String) {
        if (_stage.value != SignInStage.Form) return
        _stage.value = SignInStage.Finishing
        viewModelScope.launch {
            _stage.value = try {
                google.signIn(cookies)
                SignInStage.Done
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                SignInStage.Failed(failure.message ?: "Couldn't finish signing in.")
            }
        }
    }

    fun retry() {
        _stage.value = SignInStage.Form
    }
}

@Composable
fun SignInRoute() {
    val container = LocalContainer.current
    val nav = LocalNav.current
    val viewModel = viewModel { SignInViewModel(container.google) }
    val stage by viewModel.stage.collectAsStateWithLifecycle()
    var host by remember { mutableStateOf("accounts.google.com") }
    var progress by remember { mutableIntStateOf(0) }
    var web by remember { mutableStateOf<WebView?>(null) }
    // Set once Google passes the session on to YouTube. From then on the page is hidden, so
    // the YouTube website itself is never shown inside the app.
    var handingOver by remember { mutableStateOf(false) }

    if (stage == SignInStage.Done) {
        androidx.compose.runtime.LaunchedEffect(Unit) { nav.back() }
    }
    // Back steps through Google's pages first, the way it would in a browser.
    BackHandler(enabled = stage == SignInStage.Form && !handingOver && web?.canGoBack() == true) { web?.goBack() }

    SignInScreen(
        stage = if (handingOver && stage == SignInStage.Form) SignInStage.Finishing else stage,
        host = host,
        progress = progress,
        onClose = nav.back,
        onRetry = {
            handingOver = false
            viewModel.retry()
        },
    ) {
        GoogleSignInPage(
            onHost = { if (isYouTube(it)) handingOver = true else host = it },
            onProgress = { progress = it },
            onSession = viewModel::onSession,
            onCreated = { web = it },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * The frame around Google's page. It always shows which site the page is on, so the user can
 * see that the password goes to Google and nowhere else.
 */
@Composable
fun SignInScreen(
    stage: SignInStage,
    host: String,
    progress: Int,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    page: @Composable () -> Unit,
) {
    val colors = NeptubeTheme.colors
    Column(Modifier.fillMaxSize().background(colors.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 20.dp, top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Close sign-in", onClose)
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text("Sign in to YouTube", style = Type.Headline, color = colors.ink, maxLines = 1)
                Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, null, Modifier.size(13.dp), tint = colors.muted)
                    Text(host, Modifier.padding(start = 5.dp), style = Type.Label, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp)) {
            androidx.compose.animation.AnimatedVisibility(stage == SignInStage.Form && progress in 1..99, enter = fadeIn(), exit = fadeOut()) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = colors.primaryText,
                    trackColor = Color.Transparent,
                    drawStopIndicator = {},
                )
            }
        }

        Box(Modifier.fillMaxWidth().weight(1f).imePadding()) {
            // The page stays alive under the "Signing you in" message until its session is read.
            if (stage == SignInStage.Form || stage == SignInStage.Finishing) {
                Box(
                    Modifier.fillMaxSize().alpha(if (stage == SignInStage.Form) 1f else 0f).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
                ) { page() }
            }
            when (stage) {
                SignInStage.Form -> Unit

                SignInStage.Finishing, SignInStage.Done -> Column(
                    Modifier.align(Alignment.Center).padding(horizontal = 32.dp).widthIn(max = 360.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = colors.primaryText, strokeWidth = 2.5.dp)
                    Text("Signing you in", Modifier.padding(top = 20.dp), style = Type.Section, color = colors.ink)
                    Text(
                        "Your YouTube session is being encrypted with a key kept in the Android Keystore.",
                        Modifier.padding(top = 8.dp),
                        style = Type.Body,
                        color = colors.muted,
                        textAlign = TextAlign.Center,
                    )
                }

                is SignInStage.Failed -> Column(
                    Modifier.align(Alignment.Center).padding(horizontal = 32.dp).widthIn(max = 360.dp).navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Sign-in didn't finish", style = Type.Section, color = colors.ink)
                    Text(stage.message, style = Type.Body, color = colors.muted, textAlign = TextAlign.Center)
                    PrimaryButton("Try again", onRetry, Modifier.padding(top = 12.dp))
                    QuietButton("Not now", onClose)
                }
            }
        }
    }
}

/**
 * Google's own sign-in page. Nothing is injected into it and nothing typed into it is read.
 * The only thing taken from it is the set of cookies youtube.com ends up with, once, after
 * Google has handed over to YouTube. The page's own copy is wiped straight after, so the
 * encrypted copy in the vault is the only one left on the device.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun GoogleSignInPage(
    onHost: (String) -> Unit,
    onProgress: (Int) -> Unit,
    onSession: (String) -> Unit,
    onCreated: (WebView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnHost by rememberUpdatedState(onHost)
    val currentOnProgress by rememberUpdatedState(onProgress)
    val currentOnSession by rememberUpdatedState(onSession)

    AndroidView(
        modifier = modifier,
        factory = { context ->
            val cookies = CookieManager.getInstance()
            var handedOver = false
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.setSupportMultipleWindows(false)
                cookies.setAcceptCookie(true)

                webViewClient = object : WebViewClient() {
                    // Sign-in never needs anything but https.
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                        request.url.scheme != "https"

                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                        url.toUri().host?.let { currentOnHost(it) }
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        val host = url.toUri().host ?: return
                        currentOnHost(host)
                        if (handedOver || !isYouTube(host)) return
                        val session = cookies.getCookie(GoogleAccount.ORIGIN)
                        if (!GoogleAccount.isSignedInSession(session)) return
                        handedOver = true
                        view.stopLoading()
                        currentOnSession(session)
                        forgetBrowserData(view)
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView, newProgress: Int) = currentOnProgress(newProgress)
                }

                // Always start from a clean page, never from a half-finished earlier attempt.
                cookies.removeAllCookies { loadUrl(GoogleAccount.SIGN_IN_URL) }
                onCreated(this)
            }
        },
        onRelease = { view ->
            view.stopLoading()
            forgetBrowserData(view)
            view.destroy()
        },
    )
}

private fun isYouTube(host: String) = host == "youtube.com" || host.endsWith(".youtube.com")

private fun forgetBrowserData(view: WebView) {
    CookieManager.getInstance().apply {
        removeAllCookies(null)
        flush()
    }
    WebStorage.getInstance().deleteAllData()
    view.clearCache(true)
    view.clearHistory()
    view.clearFormData()
}
