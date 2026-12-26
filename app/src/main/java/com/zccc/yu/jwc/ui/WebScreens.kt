package com.zccc.yu.jwc.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.Base64
import android.util.Log
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.zccc.yu.jwc.App
import com.zccc.yu.jwc.data.RequestLog
import com.zccc.yu.jwc.net.Eams
import com.zccc.yu.jwc.net.WebViewCookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

enum class LoginStep { Loading, Unified, Portal, Eams, Done }

private fun stepOf(url: String?): LoginStep {
    val raw = url.orEmpty()
    val uri = url?.let(Uri::parse) ?: return LoginStep.Loading
    val host = uri.host.orEmpty()
    val path = uri.path.orEmpty()
    return when {
        // localLogin.action is an intermediate CAS SSO ticket exchange step; never close LoginScreen here!
        host.equals(Eams.HOST, ignoreCase = true) && path.contains("localLogin", ignoreCase = true) -> LoginStep.Loading
        host.equals(Eams.HOST, ignoreCase = true) && path.contains("login.action", ignoreCase = true) -> LoginStep.Eams
        host.equals(Eams.HOST, ignoreCase = true) && path.startsWith("/eams/") &&
            !path.contains("login", ignoreCase = true) && !path.contains("logout", ignoreCase = true) -> LoginStep.Done
        // Only treat the exact app_center route on exact aTrust host as logged-in portal.
        host.equals(Eams.ATRUST_HOST, ignoreCase = true) && raw.contains("app_center") -> LoginStep.Portal
        Eams.isTrustedAuthHost(host) -> LoginStep.Unified
        else -> LoginStep.Loading
    }
}

private const val INSPECT_EAMS_JS = """
(function(){
  try {
    var cap = document.querySelector('input[name*=captcha],input[name*=validate],input[name*=checkCode],input[name*=verify]');
    var hasCaptcha = !!(cap && cap.offsetParent !== null);
    var captchaData = '';
    if (hasCaptcha) {
      var img = document.querySelector('img[src*=captcha],img[src*=Captcha],img[src*=code],img[src*=Code],img[src*=validate],img[id*=captcha],img[id*=code]');
      if (!img && cap.parentElement) img = cap.parentElement.querySelector('img');
      if (img && img.complete && img.naturalWidth > 0) {
        try {
          var c = document.createElement('canvas');
          c.width = img.naturalWidth;
          c.height = img.naturalHeight;
          c.getContext('2d').drawImage(img, 0, 0);
          captchaData = c.toDataURL('image/png');
        } catch (e) {}
      }
    }
    var err = '';
    var els = document.querySelectorAll('.actionError,.error,#error,[id*=error],[class*=error],.ui-state-error');
    for (var i = 0; i < els.length; i++) {
      var t = (els[i].innerText || '').trim();
      if (t && t.length < 120) { err = t; break; }
    }
    return JSON.stringify({hasCaptcha: hasCaptcha, captchaData: captchaData, error: err});
  } catch (e) {
    return JSON.stringify({hasCaptcha: false, captchaData: '', error: ''});
  }
})();
"""

private const val REFRESH_CAPTCHA_JS = """
(function(){
  var img = document.querySelector('img[src*=captcha],img[src*=Captcha],img[src*=code],img[src*=Code],img[src*=validate],img[id*=captcha],img[id*=code]');
  if (img) {
    img.click();
    return 'clicked';
  }
  return 'noimg';
})();
"""

private fun submitEamsLoginJs(user: String, pass: String, captcha: String) = """
(function(u, p, capVal){
  try {
    var pw = document.querySelector('#password,input[name="password"],input[type=password]');
    if (!pw) return 'nopw';
    var form = pw.form || document;
    var un = form.querySelector('#username,input[name="username"],input[name="userName"],input[name="loginName"]');
    if (!un) {
      var texts = form.querySelectorAll('input[type=text],input:not([type])');
      for (var i = 0; i < texts.length; i++) {
        if (texts[i].offsetParent !== null) { un = texts[i]; break; }
      }
    }
    if (!un) return 'nouser';
    function setVal(el, v){
      el.focus();
      el.value = v;
      el.dispatchEvent(new Event('input', {bubbles:true}));
      el.dispatchEvent(new Event('change', {bubbles:true}));
      el.blur();
    }
    setVal(un, u);
    setVal(pw, p);
    var cap = form.querySelector('input[name*=captcha],input[name*=validate],input[name*=checkCode],input[name*=verify]');
    if (cap && cap.offsetParent !== null) setVal(cap, capVal);
    var btn = form.querySelector('input[type=submit],button[type=submit],input[name=submitBtn],#submitBtn,.submit_button,input[value="登录"],button');
    if (btn) { btn.click(); return 'clicked:' + (un.name || un.id) + '/' + (pw.name || pw.id); }
    if (typeof window.checkLogin === 'function') { window.checkLogin(); return 'checkLogin'; }
    if (pw.form) { pw.form.submit(); return 'submitted'; }
    return 'nobtn';
  } catch (e) { return 'err:' + e.message; }
})(${JSONObject.quote(user)}, ${JSONObject.quote(pass)}, ${JSONObject.quote(captcha)});
"""

private fun decodeDataUrl(dataUrl: String): ImageBitmap? {
    val idx = dataUrl.indexOf("base64,")
    if (idx < 0) return null
    return runCatching {
        val bytes = Base64.decode(dataUrl.substring(idx + 7), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}

@SuppressLint("SetJavaScriptEnabled")
fun WebView.setupForEams() {
    if ((context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
        WebView.setWebContentsDebuggingEnabled(true)
    }
    layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
    )
    setBackgroundColor(android.graphics.Color.WHITE)
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    settings.useWideViewPort = true
    settings.loadWithOverviewMode = true
    settings.builtInZoomControls = true
    settings.displayZoomControls = false
    settings.setSupportMultipleWindows(true)
    settings.javaScriptCanOpenWindowsAutomatically = true
    settings.userAgentString = Eams.DESKTOP_UA
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
}

private fun rewriteJwcDirectToAtrust(url: String?): String? {
    val raw = url ?: return null
    val uri = Uri.parse(raw)
    if (uri.host.equals("jwc3.yangtzeu.edu.cn", ignoreCase = true)) {
        return uri.buildUpon()
            .scheme("https")
            .encodedAuthority(Eams.HOST)
            .build()
            .toString()
    }
    return null
}

/**
 * Intercepts target="_blank" and window.open('', '_blank') + async location assignment
 * (used by Sangfor aTrust portal app cards) and redirects them into [targetWebView].
 */
private fun handleNewWindow(targetWebView: WebView, resultMsg: Message?): Boolean {
    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
    val popup = WebView(targetWebView.context).apply {
        setupForEams()
        webViewClient = object : WebViewClient() {
            private fun forward(url: String?): Boolean {
                if (url.isNullOrBlank() || url == "about:blank") return false
                val targetUrl = rewriteJwcDirectToAtrust(url) ?: url
                val parsed = Uri.parse(targetUrl)
                val schemeOk = parsed.scheme.equals("https", ignoreCase = true)
                val hostOk = Eams.isAllowedWebHost(parsed.host.orEmpty())
                if (schemeOk && hostOk) {
                    RequestLog.record("WebView popup -> ${RequestLog.sanitizeUrl(targetUrl)}")
                    targetWebView.loadUrl(targetUrl)
                } else {
                    RequestLog.record("WebView popup blocked -> ${RequestLog.sanitizeUrl(targetUrl)}")
                }
                stopLoading()
                destroy()
                return true
            }
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                forward(request.url?.toString())
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                forward(url)
            }
        }
    }
    transport.webView = popup
    resultMsg.sendToTarget()
    return true
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(canCancel: Boolean, onCancel: () -> Unit, onLoggedIn: () -> Unit) {
    val ctx = LocalContext.current
    val app = App.instance
    val saved = remember { app.creds.load() }

    var step by remember { mutableStateOf(LoginStep.Loading) }
    var progress by remember { mutableIntStateOf(0) }
    var rememberPwd by remember { mutableStateOf(app.prefs.rememberEamsPassword) }
    var username by remember { mutableStateOf(saved?.first.orEmpty()) }
    var password by remember { mutableStateOf(saved?.second.orEmpty()) }
    var captcha by remember { mutableStateOf("") }
    var hasCaptcha by remember { mutableStateOf(false) }
    var captchaBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var showPassword by remember { mutableStateOf(false) }
    var nativeEamsMode by remember { mutableStateOf(true) }
    var submitting by remember { mutableStateOf(false) }
    var eamsError by remember { mutableStateOf<String?>(null) }
    var finished by remember { mutableStateOf(false) }
    var autoSsoTriggered by remember { mutableStateOf(false) }
    var tipExpanded by remember { mutableStateOf(false) }
    var tipDismissed by remember { mutableStateOf(false) }
    var netError by remember { mutableStateOf<String?>(null) }

    val webView = remember {
        WebView(ctx).apply {
            setupForEams()
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
                override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?): Boolean =
                    handleNewWindow(view, resultMsg)
                override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                    Log.d("YuEams", "JS[${msg.messageLevel()}] ${msg.message()} (${RequestLog.sanitizeUrl(msg.sourceId())}:${msg.lineNumber()})")
                    if (msg.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        RequestLog.record("WebView JS error: ${msg.message()}")
                    }
                    return super.onConsoleMessage(msg)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val raw = request.url?.toString()
                    Log.d("YuEams", "override: ${RequestLog.sanitizeUrl(raw)}")
                    val rewritten = rewriteJwcDirectToAtrust(raw)
                    if (rewritten != null) {
                        RequestLog.record("Rewrite HTTP jwc3 -> ${RequestLog.sanitizeUrl(rewritten)}")
                        view.loadUrl(rewritten)
                        return true
                    }
                    return false
                }
                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    Log.d("YuEams", "pageStarted: ${RequestLog.sanitizeUrl(url)}")
                    netError = null
                    val next = stepOf(url)
                    if (next != step) {
                        step = next
                        tipDismissed = false
                        tipExpanded = false
                    }
                }
                private fun maybeJumpFromPortal(view: WebView, url: String?) {
                    val next = stepOf(url)
                    if (next != step) {
                        step = next
                        tipDismissed = false
                        tipExpanded = false
                    }
                    if (next == LoginStep.Portal && !autoSsoTriggered) {
                        autoSsoTriggered = true
                        RequestLog.record("Reached app_center, auto-navigating to EAMS SSO")
                        view.postDelayed({ view.loadUrl(Eams.CAS_JWC_SSO) }, 600)
                    }
                }
                override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    Log.d("YuEams", "historyUpdate: ${RequestLog.sanitizeUrl(url)}")
                    maybeJumpFromPortal(view, url)
                }
                override fun onPageFinished(view: WebView, url: String?) {
                    Log.d("YuEams", "pageFinished: ${RequestLog.sanitizeUrl(url)} title=${view.title}")
                    maybeJumpFromPortal(view, url)
                    when (step) {
                        LoginStep.Eams -> {
                            submitting = false
                            fun inspect(retry: Boolean) {
                                view.evaluateJavascript(INSPECT_EAMS_JS) { raw ->
                                    runCatching {
                                        val unwrapped = JSONObject("{\"v\":$raw}").getString("v")
                                        val obj = JSONObject(unwrapped)
                                        val cap = obj.optBoolean("hasCaptcha", false)
                                        hasCaptcha = cap
                                        val dataUrl = obj.optString("captchaData", "")
                                        val bmp = decodeDataUrl(dataUrl)
                                        if (bmp != null) {
                                            captchaBitmap = bmp
                                        } else if (cap && retry) {
                                            view.postDelayed({ inspect(false) }, 450)
                                        }
                                        val err = obj.optString("error", "").trim()
                                        if (err.isNotEmpty()) eamsError = err
                                    }
                                }
                            }
                            inspect(true)
                        }
                        LoginStep.Done -> if (!finished) {
                            finished = true
                            submitting = false
                            CookieManager.getInstance().flush()
                            RequestLog.record("WebView login completed at ${RequestLog.sanitizeUrl(url)}")
                            onLoggedIn()
                        }
                        else -> Unit
                    }
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    val safeUrl = RequestLog.sanitizeUrl(request.url?.toString())
                    Log.e("YuEams", "webError main=${request.isForMainFrame} code=${error.errorCode} desc=${error.description} url=$safeUrl")
                    if (request.isForMainFrame) {
                        submitting = false
                        val desc = error.description?.toString().orEmpty()
                        RequestLog.record("WebView error ${error.errorCode}: $desc ($safeUrl)")
                        netError = "无法连接到教务系统（$desc）。若当前处于夜间（如 23:00 后）服务器封闭时段，可先返回离线查看课表。"
                    }
                }
                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                    Log.e("YuEams", "httpError main=${request.isForMainFrame} status=${errorResponse.statusCode} url=${RequestLog.sanitizeUrl(request.url?.toString())}")
                }
                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                    Log.e("YuEams", "sslError primary=${error.primaryError} url=${RequestLog.sanitizeUrl(error.url)}")
                    super.onReceivedSslError(view, handler, error)
                }
            }
            loadUrl(Eams.ATRUST_PORTAL)
        }
    }
    DisposableEffect(Unit) { onDispose { webView.stopLoading(); webView.destroy() } }
    BackHandler(enabled = true) {
        if (step == LoginStep.Eams && !nativeEamsMode) {
            nativeEamsMode = true
        } else if (webView.canGoBack()) {
            webView.goBack()
        } else if (canCancel) {
            onCancel()
        }
    }

    fun submitNativeEams() {
        val u = username.trim()
        val p = password
        val c = captcha.trim()
        if (u.isEmpty() || p.isEmpty()) {
            eamsError = "请输入教务系统账号和密码"
            return
        }
        if (hasCaptcha && c.isEmpty()) {
            eamsError = "请输入图中验证码"
            return
        }
        eamsError = null
        submitting = true
        if (rememberPwd) {
            app.creds.save(u, p)
        }
        webView.evaluateJavascript(submitEamsLoginJs(u, p, c)) { raw ->
            val res = raw?.trim('"').orEmpty()
            RequestLog.record("EAMS native submit -> $res")
            val succeeded = res.startsWith("clicked:") || res == "checkLogin" || res == "submitted"
            if (!succeeded) {
                submitting = false
                eamsError = "自动提交未找到表单（$res），可尝试刷新或切到原网页"
            }
        }
    }

    fun refreshCaptcha() {
        captcha = ""
        webView.evaluateJavascript(REFRESH_CAPTCHA_JS) {
            webView.postDelayed({
                webView.evaluateJavascript(INSPECT_EAMS_JS) { raw ->
                    runCatching {
                        val unwrapped = JSONObject("{\"v\":$raw}").getString("v")
                        val obj = JSONObject(unwrapped)
                        decodeDataUrl(obj.optString("captchaData", ""))?.let { captchaBitmap = it }
                    }
                }
            }, 500)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (step) {
                            LoginStep.Unified -> "统一身份认证（aTrust）"
                            LoginStep.Portal -> "正在进入教务系统…"
                            LoginStep.Eams -> "教务系统登录（备用）"
                            else -> "登录教务系统"
                        }
                    )
                },
                navigationIcon = {
                    if (canCancel) IconButton(onClick = onCancel) { Icon(Icons.Default.Close, "关闭") }
                },
                actions = {
                    if (step == LoginStep.Eams) {
                        TextButton(onClick = { nativeEamsMode = !nativeEamsMode }) {
                            Text(if (nativeEamsMode) "原网页" else "简洁登录")
                        }
                    } else if (step == LoginStep.Portal || step == LoginStep.Unified) {
                        TextButton(onClick = {
                            netError = null
                            webView.loadUrl(Eams.CAS_JWC_SSO)
                        }) { Text("进入教务") }
                    }
                    IconButton(onClick = {
                        netError = null
                        eamsError = null
                        submitting = false
                        autoSsoTriggered = false
                        webView.loadUrl(Eams.ATRUST_PORTAL)
                    }) { Icon(Icons.Default.Refresh, "重新加载") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())

            Box(Modifier.weight(1f).fillMaxWidth()) {
                // Keep WebView mounted so its session, cookies, and JS encryption stay intact.
                AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())

                // Step 2: clean Material 3 native form over the broken legacy EAMS desktop layout.
                if (step == LoginStep.Eams && nativeEamsMode && netError == null) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                                    Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                                    Spacer(Modifier.width(10.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            "教务系统独立账号登录",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        )
                                        Text(
                                            "注意：教务系统与统一身份认证不是同一个账号，密码也不同；初始密码请查看辅导员通知。",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = username,
                                onValueChange = { username = it; eamsError = null },
                                label = { Text("教务账号（学号）") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                modifier = Modifier.fillMaxWidth(),
                            )

                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it; eamsError = null },
                                label = { Text("教务密码") },
                                singleLine = true,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation('*'),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Ascii,
                                    autoCorrectEnabled = false,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(onDone = { submitNativeEams() }),
                                trailingIcon = {
                                    TextButton(onClick = { showPassword = !showPassword }) {
                                        Text(if (showPassword) "隐藏" else "显示")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )

                            if (hasCaptcha) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    OutlinedTextField(
                                        value = captcha,
                                        onValueChange = { captcha = it; eamsError = null },
                                        label = { Text("验证码") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(onDone = { submitNativeEams() }),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.height(52.dp).width(116.dp).clickable { refreshCaptcha() },
                                    ) {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            if (captchaBitmap != null) {
                                                Image(
                                                    bitmap = captchaBitmap!!,
                                                    contentDescription = "点击刷新验证码",
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.fillMaxSize().padding(4.dp),
                                                )
                                            } else {
                                                Text("点此加载", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                }
                            }

                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("记住教务密码", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "使用 Android Keystore 加密，仅保存在本机",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = rememberPwd,
                                    onCheckedChange = {
                                        rememberPwd = it
                                        app.prefs.rememberEamsPassword = it
                                        if (!it) app.creds.clear()
                                    },
                                )
                            }

                            if (eamsError != null) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        eamsError!!,
                                        modifier = Modifier.padding(12.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                            }

                            Button(
                                onClick = { submitNativeEams() },
                                enabled = !submitting,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) {
                                if (submitting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text("正在登录…")
                                } else {
                                    Text("登录教务系统")
                                }
                            }

                            OutlinedButton(
                                onClick = { nativeEamsMode = false },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("需要找回密码或查看原网页？点此切换")
                            }
                        }
                    }
                }

                if (netError != null) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    ) {
                        Column(
                            Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.height(12.dp))
                            Text("连接教务系统失败", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            Text(netError!!, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(20.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedButton(onClick = onCancel) { Text("先离线进入") }
                                Button(onClick = { netError = null; webView.loadUrl(Eams.ATRUST_PORTAL) }) { Text("重试") }
                            }
                        }
                    }
                }
            }

            // Bottom helper bar on Step 1 (aTrust / CAS + SMS) and Portal auto-jump.
            if (!tipDismissed && (step == LoginStep.Unified || step == LoginStep.Portal)) {
                Surface(
                    tonalElevation = 4.dp,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Row(
                            Modifier.fillMaxWidth().clickable { tipExpanded = !tipExpanded },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Info, null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (step == LoginStep.Portal) "已进入门户，正在自动打开“教务系统”（未跳转请手动点击）"
                                else "统一身份认证（完成后将自动经门户免密进入教务系统）",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(if (tipExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp, "展开或收起")
                            IconButton(onClick = { tipDismissed = true }) { Icon(Icons.Default.Close, "隐藏提示") }
                        }
                        AnimatedVisibility(visible = tipExpanded) {
                            Text(
                                "使用学校统一身份认证账号登录（如遇短信验证请正常完成）。登录成功后会自动点击 aTrust 门户里的「教务系统」走单点登录，无需再输教务密码。",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private val staticProxyHttp: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .cookieJar(WebViewCookieJar)
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
}

private fun mimeForUrl(url: String, contentType: String?): String {
    val clean = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    val path = Uri.parse(url).path.orEmpty().lowercase()
    return when {
        path.endsWith(".js") -> "application/javascript"
        path.endsWith(".css") -> "text/css"
        path.endsWith(".png") -> "image/png"
        path.endsWith(".gif") -> "image/gif"
        path.endsWith(".jpg") || path.endsWith(".jpeg") -> "image/jpeg"
        path.endsWith(".svg") -> "image/svg+xml"
        path.endsWith(".woff2") -> "font/woff2"
        path.endsWith(".woff") -> "font/woff"
        clean.isNotBlank() -> clean
        else -> "application/octet-stream"
    }
}

private fun isPortalSessionExpiredUrl(url: String?): Boolean {
    val uri = url?.let(Uri::parse) ?: return false
    val host = uri.host.orEmpty()
    val path = uri.path.orEmpty()
    if (host.equals(Eams.ATRUST_HOST, ignoreCase = true) ||
        host.equals(Eams.CAS_HOST, ignoreCase = true)
    ) return true
    if ((host.equals(Eams.HOST, ignoreCase = true) || host.equals("jwc3.yangtzeu.edu.cn", ignoreCase = true)) &&
        (path.contains("login.action", ignoreCase = true) || path.contains("localLogin", ignoreCase = true))
    ) return true
    if (!host.equals(Eams.HOST, ignoreCase = true) &&
        !host.equals("jwc3.yangtzeu.edu.cn", ignoreCase = true) &&
        host.isNotBlank() &&
        Eams.isTrustedAuthHost(host)
    ) return true
    return false
}

private fun looksLikePortalLoginHtml(body: String): Boolean =
    body.contains("portal/shortcut.html") ||
        body.contains("/authserver/login") ||
        (body.contains("login.action") && body.contains("type=\"password\""))

private fun emptyHtmlResponse() = WebResourceResponse(
    "text/html",
    "UTF-8",
    200,
    "OK",
    emptyMap(),
    ByteArrayInputStream(ByteArray(0)),
)

/**
 * Proxies EAMS main-frame GET navigations (stripping Android WebView's automatic
 * `X-Requested-With: <packageName>` header, which tricks legacy Beangle/EAMS into omitting
 * `<html><head>` and all JS/CSS) as well as `/eams/static/` assets through OkHttp.
 */
private fun proxyPortalRequest(request: WebResourceRequest, onSessionExpired: () -> Unit): WebResourceResponse? {
    if (!request.method.equals("GET", ignoreCase = true)) return null
    val rawUrl = request.url?.toString() ?: return null
    val uri = request.url
    val host = uri.host.orEmpty()
    val path = uri.path.orEmpty()
    val isEamsMainFrame = request.isForMainFrame &&
        (host == Eams.HOST || host.equals("jwc3.yangtzeu.edu.cn", ignoreCase = true))
    val isEamsStatic = (host == Eams.HOST && path.startsWith("/eams/static/")) ||
        host.equals("jwc3.yangtzeu.edu.cn", ignoreCase = true)
    if (!isEamsMainFrame && !isEamsStatic) return null

    var currentUrl = rewriteJwcDirectToAtrust(rawUrl) ?: rawUrl
    return runCatching {
        for (hop in 0 until 6) {
            val req = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", Eams.DESKTOP_UA)
                .header("Referer", Eams.HOME)
                .header("Accept", if (isEamsMainFrame) "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8" else "*/*")
                .header("Accept-Language", "zh-CN,zh;q=0.9")
                // Explicitly NO X-Requested-With header so EAMS returns full HTML with <head>, jQuery & CSS!
                .build()
            staticProxyHttp.newCall(req).execute().use { resp ->
                if (resp.isRedirect) {
                    val loc = resp.header("Location") ?: return null
                    val resolved = resp.request.url.resolve(loc)?.toString() ?: return null
                    val nextUrl = rewriteJwcDirectToAtrust(resolved) ?: resolved
                    if (isPortalSessionExpiredUrl(nextUrl)) {
                        if (isEamsMainFrame) {
                            RequestLog.record("PortalProxy redirect -> session expired (${RequestLog.sanitizeUrl(nextUrl)})")
                            onSessionExpired()
                            return emptyHtmlResponse()
                        }
                        return null
                    }
                    currentUrl = nextUrl
                    continue
                }
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                if (isEamsMainFrame && (resp.code == 401 || resp.code == 403)) {
                    RequestLog.record("PortalProxy HTTP ${resp.code} -> session expired (${RequestLog.sanitizeUrl(currentUrl)})")
                    onSessionExpired()
                    return emptyHtmlResponse()
                }
                if (!isEamsMainFrame && (resp.code == 401 || resp.code == 403)) {
                    return null
                }
                val mime = mimeForUrl(currentUrl, resp.header("Content-Type"))
                if (isEamsMainFrame &&
                    mime.contains("html", ignoreCase = true) &&
                    looksLikePortalLoginHtml(String(bytes, Charsets.UTF_8))
                ) {
                    RequestLog.record("PortalProxy HTML -> session expired (${RequestLog.sanitizeUrl(currentUrl)})")
                    onSessionExpired()
                    return emptyHtmlResponse()
                }
                if (!resp.isSuccessful) {
                    RequestLog.record("PortalProxy HTTP ${resp.code} (${RequestLog.sanitizeUrl(currentUrl)})")
                }
                val encoding = if (mime.startsWith("text/") || mime == "application/javascript") "UTF-8" else null
                return WebResourceResponse(mime, encoding, resp.code, resp.message.ifBlank { "OK" }, emptyMap(), ByteArrayInputStream(bytes))
            }
        }
        null
    }.onFailure {
        RequestLog.record("PortalProxy err ${it.javaClass.simpleName}: ${it.message} (${RequestLog.sanitizeUrl(currentUrl)})")
    }.getOrNull()
}

/** Full EAMS web UI for everything the native screens do not cover (选课、评教 …). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortalScreen(onClose: () -> Unit, onSessionExpired: () -> Unit = {}) {
    val ctx = LocalContext.current
    var progress by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("网页版教务") }
    val expiredFired = remember { AtomicBoolean(false) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val triggerExpired: () -> Unit = remember(onSessionExpired) {
        {
            if (expiredFired.compareAndSet(false, true)) {
                mainHandler.post { onSessionExpired() }
            }
        }
    }
    val webView = remember {
        CookieManager.getInstance().flush()
        WebView(ctx).apply {
            setupForEams()
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
                override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?): Boolean =
                    handleNewWindow(view, resultMsg)
                override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                    if (msg.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        RequestLog.record("Portal JS error: ${msg.message()}")
                    }
                    return super.onConsoleMessage(msg)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    proxyPortalRequest(request, triggerExpired) ?: super.shouldInterceptRequest(view, request)
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val raw = request.url?.toString()
                    if (request.isForMainFrame && isPortalSessionExpiredUrl(raw)) {
                        RequestLog.record("Portal override -> session expired (${RequestLog.sanitizeUrl(raw)})")
                        triggerExpired()
                        return true
                    }
                    val rewritten = rewriteJwcDirectToAtrust(raw)
                    if (rewritten != null) {
                        RequestLog.record("Portal rewrite -> ${RequestLog.sanitizeUrl(rewritten)}")
                        view.loadUrl(rewritten)
                        return true
                    }
                    return false
                }
                override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    if (isPortalSessionExpiredUrl(url)) {
                        RequestLog.record("Portal history -> session expired (${RequestLog.sanitizeUrl(url)})")
                        triggerExpired()
                    }
                }
                override fun onPageFinished(view: WebView, url: String?) {
                    view.title?.takeIf { it.isNotBlank() && !it.startsWith("http") }?.let { title = it }
                    if (isPortalSessionExpiredUrl(url)) {
                        RequestLog.record("Portal finished -> session expired (${RequestLog.sanitizeUrl(url)})")
                        triggerExpired()
                    }
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    RequestLog.record("Portal webError main=${request.isForMainFrame} ${error.description} (${RequestLog.sanitizeUrl(request.url?.toString())})")
                }
                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                    if (errorResponse.statusCode >= 400) {
                        RequestLog.record("Portal httpError ${errorResponse.statusCode} (${RequestLog.sanitizeUrl(request.url?.toString())})")
                    }
                }
            }
            loadUrl(Eams.HOME)
        }
    }
    DisposableEffect(Unit) { onDispose { CookieManager.getInstance().flush(); webView.destroy() } }
    BackHandler { if (webView.canGoBack()) webView.goBack() else onClose() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
                actions = {
                    TextButton(onClick = { triggerExpired() }) { Text("重新登录") }
                    TextButton(onClick = { webView.loadUrl(Eams.HOME) }) { Text("首页") }
                    IconButton(onClick = { webView.reload() }) { Icon(Icons.Default.Refresh, "刷新") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
        }
    }
}
