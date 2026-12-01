package local.streamshortcut.tv

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.VideoView
import org.json.JSONTokener

/** Connects the channel menu, players, remote control, and Android lifecycle. */
open class MainActivity : Activity() {
    private var channels: List<Channel> = emptyList()
    private var currentChannel: Channel? = null
    private var sourcePageUrl = ""
    private var autoplayScript = "'script-error'"
    private var isInsidePlayer = false
    private var isNativeVideoReady = false
    private var reopenSettingsAfterRecreation = false

    private val playback = PlaybackState()
    private val navigation = PlaybackNavigation()
    private val selectButtonPress = PlaybackPress()
    private val handler = Handler(Looper.getMainLooper())
    private val playbackTicker = Runnable { pollPlayback() }

    // Android supplies a Context in onCreate. lateinit lets us initialize these views there.
    // Unlike nullable properties, these must be assigned before they are first used.
    private lateinit var root: FrameLayout
    private lateinit var webPlayer: WebView
    private lateinit var nativePlayer: VideoView
    private lateinit var statusLabel: TextView
    private lateinit var loadingOverlay: LoadingOverlay
    private lateinit var channelMenu: ChannelMenu

    // Fullscreen browser video is optional, so null represents "no fullscreen view".
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLanguage.wrap(base))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enterImmersiveMode()
        createPlayerViews()
        configureWebPlayer()
        autoplayScript = loadAutoplayScript()

        try {
            channels = ChannelCatalogue.parse(readAsset("channels.json"))
        } catch (exception: Exception) {
            showCatalogueError()
            return
        }

        channelMenu = ChannelMenu(
            context = this,
            channels = channels,
            onChannelSelected = { channel -> openChannel(channel) },
            onOpenSettings = { showSettings() },
        )
        root.addView(channelMenu, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        if (savedInstanceState != null) {
            channelMenu.restoreState(
                savedInstanceState.getString("search", ""),
                savedInstanceState.getString("selectedChannel", ""),
            )
        }

        showChannels()
        if (AppLanguage.selected(this).isEmpty()) {
            chooseLanguage(firstLaunch = true)
        } else if (savedInstanceState != null) {
            restorePlayback(savedInstanceState)
            if (savedInstanceState.getBoolean("settings", false)) showSettings()
        }
    }

    private fun createPlayerViews() {
        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        setContentView(root)

        webPlayer = WebView(this)
        webPlayer.setBackgroundColor(Color.BLACK)
        root.addView(webPlayer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        nativePlayer = VideoView(this)
        nativePlayer.visibility = View.GONE
        root.addView(nativePlayer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT, Gravity.CENTER))

        statusLabel = TextView(this)
        statusLabel.setTextColor(Color.WHITE)
        statusLabel.textSize = 20f
        statusLabel.setPadding(24, 18, 24, 18)
        statusLabel.setBackgroundColor(0xDD101826.toInt())
        root.addView(statusLabel, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))

        loadingOverlay = LoadingOverlay(this)
        root.addView(loadingOverlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    @SuppressLint("SetJavaScriptEnabled") // The supplied channel pages require their HTML5 players.
    private fun configureWebPlayer() {
        val settings = webPlayer.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.setSupportMultipleWindows(true)
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        // Keep "Android" so the site chooses its mobile HTML5 player.
        settings.userAgentString = settings.userAgentString.replace("; wv", "")

        webPlayer.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message,
            ): Boolean {
                return false
            }

            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (fullscreenView != null) {
                    callback.onCustomViewHidden()
                    return
                }
                fullscreenView = view
                fullscreenCallback = callback
                root.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
                enterImmersiveMode()
                if (!playback.hasStarted || playback.hasFailed) loadingOverlay.bringToFront()
            }

            override fun onHideCustomView() {
                hideFullscreenVideo()
            }
        }

        webPlayer.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                val blocked = !navigation.isAllowed(request.url)
                if (blocked) logPlayback("blocked navigation: ${request.url}")
                return blocked
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                logPlayback("page started: $url")
            }

            override fun onPageFinished(view: WebView, url: String) {
                logPlayback("page finished: $url")
                if (!playback.isBrowsing && playback.isActive && !playback.hasStarted && !playback.hasFailed) {
                    schedulePlaybackPoll()
                }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    logPlayback("page error ${error.errorCode}: ${error.description}; url=${request.url}")
                }
                if (!playback.isBrowsing && request.isForMainFrame) {
                    showPlaybackError(getString(R.string.page_error))
                }
            }
        }
    }

    // UI tests override this boundary to supply a fictional catalogue.
    protected open fun readAsset(name: String): String {
        return assets.open(name).bufferedReader(Charsets.UTF_8).use { reader -> reader.readText() }
    }

    private fun loadAutoplayScript(): String {
        return try {
            readAsset("autoplay.js")
        } catch (exception: Exception) {
            "'script-error'" // Polling will report a timeout if the bundled script is unavailable.
        }
    }

    private fun showCatalogueError() {
        AlertDialog.Builder(this)
            .setTitle(R.string.catalogue_error_title)
            .setMessage(R.string.catalogue_error_message)
            .setPositiveButton(R.string.close) { _, _ -> finish() }
            .show()
    }

    private fun openChannel(channel: Channel) {
        currentChannel = channel
        val savedIndex = getPreferences(MODE_PRIVATE).getInt("source:${channel.id}", 0)
        sourcePageUrl = channel.sourceAtSavedIndex(savedIndex).url
        restartPlayback()
    }

    private fun restorePlayback(savedState: Bundle) {
        if (savedState.getBoolean("browsing", true)) return

        val savedChannelId = savedState.getString("channel")
        for (channel in channels) {
            if (channel.id == savedChannelId) {
                currentChannel = channel
                sourcePageUrl = channel.sourceAtSavedIndex(savedState.getInt("source", 0)).url
                restartPlayback()
                return
            }
        }
    }

    private fun showSettings() {
        selectButtonPress.reset()
        val languageNameId = if (AppLanguage.selected(this) == "ro") {
            R.string.language_romanian
        } else {
            R.string.language_english
        }
        val languageName = getString(languageNameId)
        val languageOption = getString(R.string.language_setting, getString(R.string.language), languageName)
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.settings)
            .setItems(arrayOf(languageOption)) { _, _ -> chooseLanguage(firstLaunch = false) }
            .setNegativeButton(R.string.close, null)
            .create()
        dialog.show()
        dialog.listView.requestFocus()
        dialog.listView.setSelection(0)
    }

    private fun chooseLanguage(firstLaunch: Boolean) {
        val savedLanguage = AppLanguage.selected(this)
        val names = arrayOf(getString(R.string.language_romanian), getString(R.string.language_english))
        val checkedIndex = when {
            firstLaunch -> -1
            savedLanguage == "ro" -> 0
            else -> 1
        }
        val titleId = if (firstLaunch) R.string.first_language_title else R.string.language
        val builder = AlertDialog.Builder(this)
            .setTitle(titleId)
            .setSingleChoiceItems(names, checkedIndex) { dialog, selectedIndex ->
                val languageCode = if (selectedIndex == 0) "ro" else "en"
                AppLanguage.save(this, languageCode)
                dialog.dismiss()

                val displayedLanguage = resources.configuration.locales[0].language
                if (languageCode != displayedLanguage) {
                    reopenSettingsAfterRecreation = !firstLaunch
                    recreate()
                } else if (!firstLaunch) {
                    showSettings()
                } else {
                    channelMenu.restoreFocus()
                }
            }

        if (firstLaunch) builder.setCancelable(false)
        else builder.setNegativeButton(R.string.cancel) { _, _ -> showSettings() }

        val dialog = builder.create()
        if (!firstLaunch) dialog.setOnCancelListener { showSettings() }
        dialog.show()
        dialog.listView.requestFocus()
        dialog.listView.setSelection(if (savedLanguage == "en") 1 else 0)
    }

    private fun showChannels() {
        selectButtonPress.reset()
        playback.showChannels()
        loadingOverlay.hide()
        handler.removeCallbacks(playbackTicker)
        hideFullscreenVideo()
        webPlayer.stopLoading()
        stopNativePlayback()
        webPlayer.loadUrl("about:blank")
        webPlayer.visibility = View.GONE
        statusLabel.visibility = View.GONE
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        channelMenu.visibility = View.VISIBLE
        channelMenu.bringToFront()
        channelMenu.restoreFocus()
        enterImmersiveMode()
    }

    @Suppress("DEPRECATION") // Retain fullscreen behaviour on API 26 without a UI toolkit migration.
    private fun enterImmersiveMode() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_FULLSCREEN
    }

    private fun showStatusMessage(message: String) {
        statusLabel.text = message
        statusLabel.visibility = View.VISIBLE
    }

    private fun showPlaybackError(message: String) {
        logPlayback("startup failed: $message")
        playback.fail()
        handler.removeCallbacks(playbackTicker)
        if (currentChannel?.usesNativePlayer == true) {
            nativePlayer.stopPlayback()
            isNativeVideoReady = false
        }
        statusLabel.visibility = View.GONE
        loadingOverlay.showError(message)
    }

    private fun stopNativePlayback() {
        nativePlayer.stopPlayback()
        nativePlayer.visibility = View.GONE
        isNativeVideoReady = false
    }

    private fun restartPlayback() {
        val channel = currentChannel ?: return
        if (sourcePageUrl.isEmpty()) return

        selectButtonPress.reset()
        playback.startAttempt(SystemClock.elapsedRealtime())
        logPlayback("starting source: $sourcePageUrl")
        channelMenu.visibility = View.GONE
        webPlayer.visibility = View.VISIBLE
        webPlayer.bringToFront()
        statusLabel.visibility = View.GONE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handler.removeCallbacks(playbackTicker)
        hideFullscreenVideo()
        webPlayer.stopLoading()
        isInsidePlayer = channel.playerFrameSelectors.isEmpty()
        navigation.reset(sourcePageUrl, channel.allowedHosts)
        stopNativePlayback()
        loadingOverlay.showLoading(channel.name)

        if (channel.usesNativePlayer) startNativePlayback()
        else webPlayer.loadUrl(sourcePageUrl)

        schedulePlaybackPoll()
    }

    private fun startNativePlayback() {
        webPlayer.visibility = View.GONE
        nativePlayer.visibility = View.VISIBLE
        isInsidePlayer = true
        val requestGeneration = playback.generation

        nativePlayer.setOnPreparedListener { mediaPlayer ->
            if (playback.acceptsCallback(requestGeneration)) {
                isNativeVideoReady = true
                mediaPlayer.setOnInfoListener { _, information, _ ->
                    if (playback.acceptsCallback(requestGeneration) &&
                        information == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START
                    ) {
                        playbackStarted()
                    }
                    false // Let Android continue handling this informational event.
                }
                if (playback.isActive) nativePlayer.start()
            }
        }
        nativePlayer.setOnErrorListener { _, errorCode, extraCode ->
            if (playback.acceptsCallback(requestGeneration)) {
                showPlaybackError(getString(R.string.native_player_error, errorCode, extraCode))
            }
            true // We showed our own error screen; do not show Android's error dialog.
        }
        nativePlayer.setVideoURI(Uri.parse(sourcePageUrl))
    }

    private fun schedulePlaybackPoll() {
        handler.removeCallbacks(playbackTicker)
        handler.postDelayed(playbackTicker, POLL_INTERVAL_MILLIS)
    }

    private fun pollPlayback() {
        if (!playback.shouldPoll()) return
        if (playback.hasTimedOut(SystemClock.elapsedRealtime())) {
            showPlaybackError(getString(R.string.stream_timeout))
            return
        }

        val channel = currentChannel ?: return
        if (channel.usesNativePlayer) {
            if (isNativeVideoReady && nativePlayer.isPlaying && nativePlayer.currentPosition > 0) {
                playbackStarted()
            } else {
                schedulePlaybackPoll()
            }
            return
        }

        val requestGeneration = playback.generation
        val script = if (isInsidePlayer) autoplayScript else PlayerScripts.findPlayerFrame(channel.playerFrameSelectors)
        playback.pageEvaluationStarted()
        webPlayer.evaluateJavascript(script) { encodedValue ->
            // A response for a previous channel must not affect the current channel.
            if (requestGeneration == playback.generation) {
                playback.pageEvaluationFinished()
                if (playback.isActive && !playback.hasFailed && !playback.isBrowsing) {
                    handlePageResult(encodedValue)
                }
            }
        }
    }

    private fun handlePageResult(encodedValue: String?) {
        try {
            val decodedValue = JSONTokener(encodedValue ?: "null").nextValue()
            // "is" checks the type. Kotlin then lets us use it as that type.
            val result = if (decodedValue is String) decodedValue else ""
            logPlayback("page result: $result")

            if (!isInsidePlayer && navigation.trustPlayerFrame(result)) {
                isInsidePlayer = true
                playback.extendDeadline(SystemClock.elapsedRealtime())
                webPlayer.loadUrl(result, mapOf("Referer" to sourcePageUrl))
            } else if (isInsidePlayer && result == "playing") {
                playbackStarted()
                return
            } else if (isInsidePlayer && result == "media-error") {
                showPlaybackError(getString(R.string.player_error))
                return
            }
        } catch (exception: Exception) {
            // A half-loaded page may not return JSON yet. The bounded next poll retries it.
        }
        schedulePlaybackPoll()
    }

    private fun playbackStarted() {
        logPlayback("playback started")
        playback.playbackStarted()
        statusLabel.visibility = View.GONE
        loadingOverlay.hide()
    }

    private fun hideFullscreenVideo() {
        val view = fullscreenView ?: return
        root.removeView(view)
        fullscreenView = null
        fullscreenCallback?.onCustomViewHidden()
        fullscreenCallback = null
        enterImmersiveMode()
    }

    private fun showPlaybackOptions() {
        if (playback.isBrowsing) return
        val channel = currentChannel ?: return
        val favouriteAction = if (channelMenu.isFavourite(channel)) {
            R.string.remove_favourite
        } else {
            R.string.add_favourite
        }
        val options = arrayOf(
            getString(favouriteAction),
            getString(R.string.choose_source),
            getString(R.string.retry_stream),
            getString(R.string.back_to_channels),
            getString(R.string.open_browser),
            getString(R.string.settings),
        )
        AlertDialog.Builder(this)
            .setTitle(channel.name)
            .setItems(options) { _, selectedIndex ->
                when (selectedIndex) {
                    0 -> channelMenu.toggleFavourite(channel)
                    1 -> chooseSource()
                    2 -> restartPlayback()
                    3 -> showChannels()
                    4 -> openChannelInBrowser(channel)
                    5 -> showSettings()
                }
            }
            .show()
    }

    private fun openChannelInBrowser(channel: Channel) {
        val browserUrl = channel.browserUrl ?: sourcePageUrl
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(browserUrl)))
        } catch (exception: ActivityNotFoundException) {
            showStatusMessage(getString(R.string.no_browser))
        }
    }

    private fun chooseSource() {
        val channel = currentChannel ?: return
        val names = mutableListOf<String>()
        for ((index, source) in channel.sources.withIndex()) {
            val label = if (channel.usesNativePlayer) getString(R.string.native_source) else source.name
            names.add("${index + 1} · $label")
        }
        val currentIndex = channel.sources.indexOfFirst { source -> source.url == sourcePageUrl }
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.channel_sources, channel.name))
            .setSingleChoiceItems(names.toTypedArray(), currentIndex) { dialog, selectedIndex ->
                sourcePageUrl = channel.sources[selectedIndex].url
                getPreferences(MODE_PRIVATE).edit().putInt("source:${channel.id}", selectedIndex).apply()
                dialog.dismiss()
                restartPlayback()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun togglePlayback() {
        if (playback.hasFailed) {
            restartPlayback()
        } else if (!playback.isBrowsing && currentChannel?.usesNativePlayer == true) {
            if (isNativeVideoReady) {
                if (nativePlayer.isPlaying) nativePlayer.pause() else nativePlayer.start()
            }
        } else if (isInsidePlayer) {
            val script = if (playback.hasStarted) PlayerScripts.togglePlayback else autoplayScript
            webPlayer.evaluateJavascript(script, null)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        if (!playback.isBrowsing && keyCode == KeyEvent.KEYCODE_O) {
            // An emulator keyboard shortcut; leave "o" available when typing in search.
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                selectButtonPress.reset()
                showPlaybackOptions()
            }
            return true
        }

        // Intercept before a WebView or fullscreen player can consume the remote's OK.
        if (!playback.isBrowsing && isSelectKey(keyCode)) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                selectButtonPress.down(keyCode, event.eventTime, playback.generation, event.repeatCount > 0)
            } else if (event.action == KeyEvent.ACTION_UP) {
                val action = selectButtonPress.up(keyCode, event.eventTime, playback.generation, event.isCanceled)
                when (action) {
                    PlaybackPress.Action.HOLD -> showPlaybackOptions()
                    PlaybackPress.Action.TAP -> togglePlayback()
                    PlaybackPress.Action.NONE -> Unit // Unit means there is no result or action here.
                }
            }
            return true
        }

        if (!playback.isBrowsing && keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) togglePlayback()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            if (event.repeatCount == 0) {
                if (playback.isBrowsing) showSettings() else showPlaybackOptions()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    @Deprecated("Required for Back support on the app's older Android TV versions")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (!playback.isBrowsing) showChannels() else super.onBackPressed()
    }

    override fun onSaveInstanceState(savedState: Bundle) {
        super.onSaveInstanceState(savedState)
        savedState.putBoolean("browsing", playback.isBrowsing)
        savedState.putBoolean("settings", reopenSettingsAfterRecreation)
        val channel = currentChannel
        if (channel != null) {
            savedState.putString("channel", channel.id)
            savedState.putInt("source", channel.sources.indexOfFirst { source -> source.url == sourcePageUrl })
        }
        if (::channelMenu.isInitialized) {
            savedState.putString("search", channelMenu.searchQuery())
            savedState.putString("selectedChannel", channelMenu.selectedChannelId())
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        showChannels()
    }

    override fun onResume() {
        super.onResume()
        playback.resume(SystemClock.elapsedRealtime())
        logPlayback("activity resumed")
        webPlayer.onResume()
        enterImmersiveMode()
        if (!playback.isBrowsing && currentChannel?.usesNativePlayer == true && isNativeVideoReady && !playback.hasFailed) {
            nativePlayer.start()
        }
        if (!playback.isBrowsing && !playback.hasFailed) schedulePlaybackPoll()
        loadingOverlay.resume()
    }

    override fun onPause() {
        selectButtonPress.reset()
        playback.pause()
        logPlayback("activity paused")
        handler.removeCallbacks(playbackTicker)
        loadingOverlay.pause()
        if (isNativeVideoReady) nativePlayer.pause()
        webPlayer.evaluateJavascript(PlayerScripts.pauseAllMedia, null)
        webPlayer.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        playback.destroy()
        handler.removeCallbacksAndMessages(null)
        loadingOverlay.hide()
        nativePlayer.stopPlayback()
        webPlayer.stopLoading()
        root.removeView(webPlayer)
        webPlayer.destroy()
        super.onDestroy()
    }

    /** Detailed startup logs are only available in an installed Debug build. */
    private fun logPlayback(event: String) {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            Log.d("MatroPlayback", "attempt=${playback.generation} channel=${currentChannel?.id} $event")
        }
    }

    companion object {
        private const val POLL_INTERVAL_MILLIS = 1_000L

        internal fun isSelectKey(keyCode: Int): Boolean {
            return keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        }
    }
}
