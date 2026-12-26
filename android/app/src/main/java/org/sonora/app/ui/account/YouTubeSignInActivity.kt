package org.sonora.app.ui.account

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.BrowserSessionCleaner
import org.sonora.app.core.SonoraCoreException
import org.sonora.app.core.model.YouTubeAccount
import org.sonora.app.ui.components.ResonanceGroup
import org.sonora.app.ui.components.ResonanceIcons
import org.sonora.app.ui.components.SonoraDivider
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceRadii
import org.sonora.app.ui.theme.ResonanceSizes
import org.sonora.app.ui.theme.ResonanceSpacing
import org.sonora.app.ui.theme.SonoraTheme

/** A private WebView sign-in flow with a branded welcome screen and auto-handoff to Synq. */
class YouTubeSignInActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        BrowserSessionCleaner.markDirty(this)
        try {
            CookieManager.getInstance().setAcceptCookie(true)
        } catch (_: Exception) {
            Toast.makeText(
                this,
                R.string.account_browser_unavailable,
                Toast.LENGTH_LONG,
            ).show()
            finish()
            return
        }
        setContent {
            SonoraTheme {
                YouTubeSignInFlow(
                    onFinished = ::finish,
                    onPasteCookie = {
                        setResult(RESULT_PASTE_COOKIE)
                        finish()
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        val appContext = applicationContext
        BrowserSessionCleaner.clearAsync { failure ->
            if (failure != null) {
                Log.w("account", "The browser session could not be cleared", failure)
            } else {
                BrowserSessionCleaner.markClean(appContext)
            }
        }
        super.onDestroy()
    }

    companion object {
        /** Result code asking Settings to open the manual cookie import sheet right away. */
        const val RESULT_PASTE_COOKIE = Activity.RESULT_FIRST_USER + 1
    }
}

private enum class SignInStep {
    WELCOME,
    BROWSER,
}

private enum class BusyPhase {
    DISCOVERING,
    SIGNING_IN,
}

@Composable
private fun YouTubeSignInFlow(
    onFinished: () -> Unit,
    onPasteCookie: () -> Unit,
) {
    var step by remember { mutableStateOf(SignInStep.WELCOME) }
    val colors = Resonance.colors

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.canvas,
    ) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                if (targetState == SignInStep.BROWSER) {
                    (slideInHorizontally { it / 5 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 5 } + fadeOut())
                } else {
                    (slideInHorizontally { -it / 5 } + fadeIn()) togetherWith
                        (slideOutHorizontally { it / 5 } + fadeOut())
                }
            },
            label = "youtube_sign_in_step",
        ) { activeStep ->
            when (activeStep) {
                SignInStep.WELCOME -> YouTubeSignInWelcome(
                    onContinue = { step = SignInStep.BROWSER },
                    onPasteCookie = onPasteCookie,
                    onClose = onFinished,
                )
                SignInStep.BROWSER -> YouTubeSignInBrowser(
                    onFinished = onFinished,
                    onPasteCookie = onPasteCookie,
                    onBackToWelcome = { step = SignInStep.WELCOME },
                )
            }
        }
    }
}

@Composable
private fun YouTubeSignInWelcome(
    onContinue: () -> Unit,
    onPasteCookie: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = Resonance.colors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.10f),
                        Color.Transparent,
                    ),
                    center = Offset(540f, 260f),
                    radius = 900f,
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = ResonanceSpacing.xl),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = ResonanceSpacing.sm),
                horizontalArrangement = Arrangement.End,
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(ResonanceSizes.touchTarget),
                ) {
                    Icon(
                        painter = ResonanceIcons.close,
                        contentDescription = stringResource(R.string.common_cancel),
                        tint = colors.inkMuted,
                        modifier = Modifier.size(ResonanceSizes.iconLg),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier.size(104.dp),
                    )
                }

                Spacer(modifier = Modifier.height(ResonanceSpacing.xl))

                Text(
                    text = stringResource(R.string.account_sign_in_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(ResonanceSpacing.sm))

                Text(
                    text = stringResource(R.string.account_sign_in_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = ResonanceSpacing.md),
                )

                Spacer(modifier = Modifier.height(ResonanceSpacing.xxl))

                ResonanceGroup {
                    SignInBenefitRow(
                        icon = ResonanceIcons.library,
                        title = stringResource(R.string.account_sign_in_benefit_library),
                        subtitle = stringResource(R.string.account_sign_in_benefit_library_body),
                    )
                    SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
                    SignInBenefitRow(
                        icon = ResonanceIcons.heart,
                        title = stringResource(R.string.account_sign_in_benefit_likes),
                        subtitle = stringResource(R.string.account_sign_in_benefit_likes_body),
                    )
                    SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
                    SignInBenefitRow(
                        icon = ResonanceIcons.sparkles,
                        title = stringResource(R.string.account_sign_in_benefit_recs),
                        subtitle = stringResource(R.string.account_sign_in_benefit_recs_body),
                    )
                }

                Spacer(modifier = Modifier.height(ResonanceSpacing.xl))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = ResonanceSpacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.xs),
                    modifier = Modifier.padding(bottom = ResonanceSpacing.xs),
                ) {
                    Icon(
                        painter = ResonanceIcons.lock,
                        contentDescription = null,
                        tint = colors.inkSubtle,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.account_sign_in_privacy),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkSubtle,
                        textAlign = TextAlign.Center,
                    )
                }

                Button(
                    onClick = onContinue,
                    shape = RoundedCornerShape(ResonanceRadii.lg),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text(
                        text = stringResource(R.string.account_sign_in_continue),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                TextButton(
                    onClick = onPasteCookie,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.account_sign_in_paste_instead),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.inkMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun SignInBenefitRow(
    icon: Painter,
    title: String,
    subtitle: String,
) {
    val colors = Resonance.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ResonanceSpacing.lg, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(ResonanceRadii.sm))
                .background(colors.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = colors.ink,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YouTubeSignInBrowser(
    onFinished: () -> Unit,
    onPasteCookie: () -> Unit,
    onBackToWelcome: () -> Unit,
) {
    val context = LocalContext.current
    val colors = Resonance.colors
    val application = context.applicationContext as SonoraApplication
    val coreClient = application.coreClient
    val scope = rememberCoroutineScope()
    val webView = remember {
        runCatching { WebView(context) }.getOrNull()
    }
    if (webView == null) {
        LaunchedEffectUnavailable(context, onFinished)
        return
    }

    val rejectedMessage = stringResource(R.string.settings_account_rejected)
    var cookieHeader by remember { mutableStateOf("") }
    var handoffCookieHeader by remember { mutableStateOf("") }
    var currentHost by remember { mutableStateOf(DEFAULT_HOST) }
    var isSecure by remember { mutableStateOf(true) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var accounts by remember { mutableStateOf<List<YouTubeAccount>>(emptyList()) }
    var busyPhase by remember { mutableStateOf<BusyPhase?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var autoTriggered by remember { mutableStateOf(false) }
    val busy = busyPhase != null
    val hasAuthCookies = hasYouTubeAuthCookie(cookieHeader)

    fun completeSignIn(account: YouTubeAccount, selectedCookieHeader: String) {
        busyPhase = BusyPhase.SIGNING_IN
        error = null
        scope.launch {
            try {
                coreClient.signInYouTube(selectedCookieHeader, account.id)
                // Only wipe the browser session once sign-in actually succeeds so a transient
                // failure never forces the listener to log into Google all over again.
                BrowserSessionCleaner.clear(webView)
                cookieHeader = ""
                handoffCookieHeader = ""
                webView.stopLoading()
                (context as? Activity)?.setResult(
                    Activity.RESULT_OK,
                    Intent().putExtra(EXTRA_ACCOUNT_ID, account.id),
                )
                onFinished()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = browserFailureMessage(context, failure)
                busyPhase = null
                autoTriggered = false
            }
        }
    }

    fun discoverAccounts(header: String) {
        if (busy || header.isBlank()) return
        busyPhase = BusyPhase.DISCOVERING
        error = null
        scope.launch {
            try {
                val found = coreClient.discoverYouTubeAccounts(header).accounts
                when {
                    found.isEmpty() -> {
                        error = rejectedMessage
                        busyPhase = null
                        autoTriggered = false
                    }
                    found.size == 1 -> {
                        completeSignIn(found.first(), header)
                    }
                    else -> {
                        handoffCookieHeader = header
                        accounts = found
                        busyPhase = null
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = browserFailureMessage(context, failure)
                busyPhase = null
                autoTriggered = false
            }
        }
    }

    fun inspectBrowserState(url: String?) {
        if (!url.isNullOrBlank()) {
            val parsed = runCatching { Uri.parse(url) }.getOrNull()
            parsed?.host?.takeIf { it.isNotBlank() }?.let { currentHost = it }
            isSecure = parsed?.scheme.equals("https", ignoreCase = true)
        }
        val latestHeader = browserCookieHeader()
        cookieHeader = latestHeader
        if (
            isYouTubeMusicHost(url) &&
            hasYouTubeAuthCookie(latestHeader) &&
            !autoTriggered &&
            !busy &&
            accounts.isEmpty()
        ) {
            autoTriggered = true
            discoverAccounts(latestHeader)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    DisposableEffect(webView) {
        webView.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                pageProgress = newProgress
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                inspectBrowserState(url)
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                inspectBrowserState(url)
            }
        }
        webView.loadUrl(SIGN_IN_URL)
        onDispose {
            runCatching {
                webView.stopLoading()
                (webView.parent as? ViewGroup)?.removeView(webView)
                webView.destroy()
            }
        }
    }

    BackHandler(enabled = !busy) {
        when {
            accounts.isNotEmpty() -> {
                accounts = emptyList()
                handoffCookieHeader = ""
            }
            webView.canGoBack() -> webView.goBack()
            else -> onBackToWelcome()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = ResonanceSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.xs),
        ) {
            IconButton(
                onClick = onFinished,
                enabled = !busy,
                modifier = Modifier.size(ResonanceSizes.touchTarget),
            ) {
                Icon(
                    painter = ResonanceIcons.close,
                    contentDescription = stringResource(R.string.common_cancel),
                    tint = colors.ink,
                    modifier = Modifier.size(ResonanceSizes.iconLg),
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(ResonanceRadii.pill))
                    .background(colors.surfaceHigh)
                    .padding(horizontal = ResonanceSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (isSecure) {
                    Icon(
                        painter = ResonanceIcons.lock,
                        contentDescription = stringResource(R.string.account_sign_in_secure),
                        tint = colors.accent,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                }
                Text(
                    text = currentHost,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (hasAuthCookies && !busy) {
                TextButton(
                    onClick = { discoverAccounts(cookieHeader) },
                ) {
                    Text(
                        text = stringResource(R.string.account_sign_in_done),
                        color = colors.accent,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else {
                IconButton(
                    onClick = { webView.reload() },
                    enabled = !busy,
                    modifier = Modifier.size(ResonanceSizes.touchTarget),
                ) {
                    Icon(
                        painter = ResonanceIcons.refresh,
                        contentDescription = stringResource(R.string.account_sign_in_refresh),
                        tint = colors.inkMuted,
                        modifier = Modifier.size(ResonanceSizes.iconMd),
                    )
                }
            }
        }

        if (pageProgress in 1..99) {
            LinearProgressIndicator(
                progress = { pageProgress / 100f },
                color = colors.accent,
                trackColor = colors.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
            )
        } else {
            SonoraDivider()
        }

        error?.let { message ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = ResonanceSpacing.md, vertical = ResonanceSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.sm),
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f),
                )
                if (hasAuthCookies) {
                    TextButton(onClick = { discoverAccounts(cookieHeader) }) {
                        Text(
                            text = stringResource(R.string.account_sign_in_retry),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            AndroidView(
                factory = { webView },
                modifier = Modifier.fillMaxSize(),
            )

            if (busyPhase != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.canvas.copy(alpha = 0.82f))
                        .clickable(enabled = false) {},
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
                        modifier = Modifier
                            .clip(RoundedCornerShape(ResonanceRadii.lg))
                            .background(colors.surfaceHigh)
                            .padding(horizontal = ResonanceSpacing.xxl, vertical = ResonanceSpacing.xl),
                    ) {
                        CircularProgressIndicator(
                            color = colors.accent,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = when (busyPhase) {
                                BusyPhase.DISCOVERING -> stringResource(R.string.account_sign_in_connecting)
                                BusyPhase.SIGNING_IN -> stringResource(R.string.account_sign_in_finishing)
                                null -> ""
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.ink,
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .navigationBarsPadding()
                .padding(vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            TextButton(
                onClick = onPasteCookie,
                enabled = !busy,
            ) {
                Text(
                    text = stringResource(R.string.account_sign_in_trouble_paste),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkMuted,
                )
            }
        }
    }

    if (accounts.isNotEmpty()) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                accounts = emptyList()
                handoffCookieHeader = ""
            },
            sheetState = sheetState,
            containerColor = colors.surfaceHigh,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(topStart = ResonanceRadii.sheet, topEnd = ResonanceRadii.sheet),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = ResonanceSpacing.lg)
                    .padding(bottom = ResonanceSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.settings_account_choose_profile),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.ink,
                    )
                    Text(
                        text = stringResource(R.string.account_sign_in_choose_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted,
                    )
                }

                ResonanceGroup {
                    accounts.forEachIndexed { index, account ->
                        val initial = account.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !busy) {
                                    val selectedCookieHeader = handoffCookieHeader
                                    accounts = emptyList()
                                    completeSignIn(account, selectedCookieHeader)
                                }
                                .padding(horizontal = ResonanceSpacing.lg, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(ResonanceSpacing.md),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = initial,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.accent,
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = account.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                account.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.inkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Icon(
                                painter = ResonanceIcons.chevronRight,
                                contentDescription = null,
                                tint = colors.inkSubtle,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (index < accounts.lastIndex) {
                            SonoraDivider(modifier = Modifier.padding(horizontal = ResonanceSpacing.lg))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LaunchedEffectUnavailable(
    context: Context,
    onFinished: () -> Unit,
) {
    DisposableEffect(Unit) {
        Toast.makeText(
            context,
            R.string.account_browser_unavailable,
            Toast.LENGTH_LONG,
        ).show()
        onFinished()
        onDispose {}
    }
}

/** Reads only the cookies that apply to YouTube Music. */
private fun browserCookieHeader(): String {
    val raw = try {
        CookieManager.getInstance().getCookie(YOUTUBE_COOKIE_URL)
    } catch (_: Exception) {
        null
    }
    return youTubeCookieHeader(raw)
}

/** Keeps the browser's `name=value` pairs without widening their host scope. */
internal fun youTubeCookieHeader(raw: String?): String = raw.orEmpty()
    .split(';')
    .map { pair -> pair.trim() }
    .filter { pair -> pair.contains('=') && !pair.any(Char::isWhitespace) }
    .map { pair ->
        val name = pair.substringBefore('=')
        val value = pair.substringAfter('=', "")
        if (name.isNotEmpty() && value.isNotEmpty()) "$name=$value" else ""
    }
    .filter(String::isNotEmpty)
    .joinToString("; ")

/** Whether the cookie header carries Google's signed-in YouTube Music auth tokens. */
internal fun hasYouTubeAuthCookie(header: String): Boolean {
    if (header.isBlank()) return false
    val names = header.split(';')
        .map { it.substringBefore('=').trim() }
        .toSet()
    return "SAPISID" in names || "__Secure-3PAPISID" in names || "__Secure-1PAPISID" in names
}

/** Whether [url] points at YouTube Music itself (not the Google sign-in form). */
private fun isYouTubeMusicHost(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val host = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull() ?: return false
    return host == "music.youtube.com" || host.endsWith(".music.youtube.com")
}

/** Maps a native or browser failure to a stable message for the sign-in screen. */
private fun browserFailureMessage(context: Context, failure: Exception): String =
    when (failure) {
        is SonoraCoreException -> when {
            failure.retryable ||
                failure.code == "network" ||
                failure.code == "network_blocked" ||
                failure.code == "rate_limited" -> {
                context.getString(R.string.settings_account_error_network)
            }
            failure.code == "authentication" || failure.code == "provider" -> {
                context.getString(R.string.settings_account_error_rejected)
            }
            failure.code == "storage" -> {
                context.getString(R.string.settings_account_error_storage)
            }
            else -> context.getString(R.string.settings_account_error_unknown)
        }
        else -> failure.message ?: context.getString(R.string.settings_account_error_unknown)
    }

private const val DEFAULT_HOST = "accounts.google.com"
private const val SIGN_IN_URL =
    "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"
private const val YOUTUBE_COOKIE_URL = "https://music.youtube.com/"

/** The account id returned after the WebView handoff. It carries no credential. */
const val EXTRA_ACCOUNT_ID = "org.sonora.app.extra.YOUTUBE_ACCOUNT_ID"
