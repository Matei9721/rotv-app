(function () {
    var video = document.querySelector('#plrboss video, video');
    if (video && !video.paused && video.readyState >= 2 && video.currentTime > 0) return 'playing';

    // Ask the site's own player to start. It owns HLS setup and fallback handling.
    // A synthetic click or an early video.play() can bypass that setup and leave
    // WebView trying to play the raw HLS URL instead of the site's working engine.
    var sitePlayer = window.plk;
    if (sitePlayer && typeof sitePlayer.api === 'function' && sitePlayer.api('id') === 'plrboss') {
        if (!window.__streamShortcutPlayerRequested) {
            window.__streamShortcutPlayerRequested = true;
            sitePlayer.api('play');
            // Starting may replace the video element. Check its state on the next poll.
            return 'starting';
        }
        if (video && video.error) return 'media-error';
        return video ? 'starting' : 'waiting';
    }

    if (video && video.error) return 'media-error';
    // Press only the player control observed on the supplied page, once per load.
    // Never click arbitrary links, advertisements, permission or download prompts.
    if (!window.__streamShortcutPressed) {
        var labels = document.querySelectorAll('#plrboss noindex');
        for (var i = 0; i < labels.length; i++) {
            if (/^Apasa pentru Play\s*$/i.test(labels[i].textContent.trim())) {
                var control = labels[i].parentElement.parentElement.parentElement;
                var hit = control.querySelector('pjsdiv[style*="pointer-events: auto"]');
                if (hit) {
                    window.__streamShortcutPressed = true;
                    hit.dispatchEvent(new MouseEvent('click', {bubbles: true, cancelable: true, view: window}));
                }
                break;
            }
        }
    }
    // The webpage must finish attaching its HLS engine first. Calling play() on
    // an unprepared <video> can start WebView's native HLS path instead, racing
    // the site's player and sending it to a broken fallback stream.
    if (video && video.readyState >= 1 && !video.__shortcutRequested) {
        video.__shortcutRequested = true;
        video.autoplay = true;
        video.playsInline = true;
        var play = video.play();
        if (play && play.catch) play.catch(function () { video.__shortcutRequested = false; });
    }
    return video ? 'starting' : 'waiting';
})()
