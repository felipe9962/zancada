package app.zancada.ui.workout

import android.annotation.SuppressLint
import android.util.Log
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale

private const val TAG = "ProgramVideo"

/** The page the player lives in claims this origin, which YouTube asks of every embed. */
private const val ORIGIN = "https://zancada.app"

/**
 * A YouTube walk filmed at eye level, muted, without controls, looping. It lives as long as the
 * workout, not the screen it shows on, so a pause stops it where it was instead of starting it over.
 */
class WalkPlayer internal constructor(val view: WebView) {
    @Volatile private var playing = false
    @Volatile private var rate = 1f

    /** Plays while [playing] and at [rate], so the scenery keeps the belt's pace. */
    fun want(playing: Boolean, rate: Float) {
        this.playing = playing
        this.rate = rate
        view.evaluateJavascript("window.want && want(${wish()})", null)
    }

    internal fun wish() = "$playing, ${"%.2f".format(Locale.ROOT, rate)}"
}

/**
 * A [WalkPlayer] for [videoId], or null without one. [onUnavailable] fires when YouTube refuses the
 * walk or there is no connection, so the screen can show the route instead.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun rememberWalkPlayer(videoId: String?, onUnavailable: () -> Unit): WalkPlayer? {
    if (videoId == null) return null
    val context = LocalContext.current
    val unavailable by rememberUpdatedState(onUnavailable)
    val player = remember(videoId) {
        val view = WebView(context).apply {
            // Sized to its content, a WebView gives the page a viewport 0 px tall and the player vanishes.
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(android.graphics.Color.BLACK)
            settings.javaScriptEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.domStorageEnabled = true
            isFocusable = false
            isClickable = false
        }
        WalkPlayer(view).also { player ->
            view.addJavascriptInterface(
                object {
                    /** The page asks once the player is ready, so a wish made while it loaded is not lost. */
                    @JavascriptInterface fun wanted(): String = player.wish()
                    @JavascriptInterface fun error(code: Int) {
                        Log.w(TAG, "error $code")
                        view.post { unavailable() }
                    }
                },
                "Zancada",
            )
            view.loadDataWithBaseURL("$ORIGIN/", page(videoId), "text/html", "utf-8", null)
        }
    }
    DisposableEffect(player) { onDispose { player.view.destroy() } }
    return player
}

/** Shows [player]. Taps go to the sand's buttons, never to the walk. */
@Composable
fun ProgramVideo(player: WalkPlayer, modifier: Modifier = Modifier) {
    AndroidView(
        factory = {
            // Back from a pause, the walk leaves the frame it was shown in before.
            (player.view.parent as? ViewGroup)?.removeView(player.view)
            player.view
        },
        modifier = modifier,
    )
}

private fun page(videoId: String) = """
<!doctype html>
<html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>html,body{margin:0;height:100%;overflow:hidden;background:transparent}#p{position:fixed;top:0;left:0;width:100vw;height:100vh;border:0;pointer-events:none}</style>
</head><body><div id="p"></div>
<script>
var player = null, ready = false, wanted = { playing: true, rate: 1 };
function want(playing, rate) { wanted = { playing: playing, rate: rate }; apply(); }
function apply() {
  if (!ready) return;
  player.setPlaybackRate(wanted.rate);
  if (wanted.playing) player.playVideo(); else player.pauseVideo();
}
function onYouTubeIframeAPIReady() {
  player = new YT.Player('p', {
    videoId: '$videoId', width: '100%', height: '100%',
    playerVars: { autoplay: 1, mute: 1, controls: 0, disablekb: 1, fs: 0, rel: 0, iv_load_policy: 3,
                  playsinline: 1, loop: 1, playlist: '$videoId', origin: '$ORIGIN' },
    events: {
      onReady: function () { ready = true; player.mute(); var w = Zancada.wanted().split(','); want(w[0] === 'true', parseFloat(w[1])); },
      onError: function (e) { Zancada.error(e.data); }
    }
  });
}
</script>
<script src="https://www.youtube.com/iframe_api" onerror="Zancada.error(-1)"></script>
</body></html>
"""
