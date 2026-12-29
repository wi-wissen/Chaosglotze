package net.wi7.chaosglotze

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import net.wi7.chaosglotze.data.ConfigStore
import net.wi7.chaosglotze.data.Library
import net.wi7.chaosglotze.data.MediaApi
import net.wi7.chaosglotze.nav.Navigator
import net.wi7.chaosglotze.nav.Shell
import net.wi7.chaosglotze.ui.GlotzeTheme
import net.wi7.chaosglotze.ui.LoadCache
import net.wi7.chaosglotze.update.AppUpdater
import net.wi7.chaosglotze.update.LocalUpdateController
import net.wi7.chaosglotze.update.UpdateDialogHost
import okhttp3.OkHttpClient

/** Everything that lives as long as the process. */
class Container(val api: MediaApi, val library: Library, val config: ConfigStore) {
    val loads = LoadCache()
    val navigator = Navigator()
}

val LocalContainer = staticCompositionLocalOf<Container> { error("no container") }

@OptIn(ExperimentalCoroutinesApi::class)
class GlotzeApp : Application(), SingletonImageLoader.Factory {
    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
            // Some community servers ask for a recognisable client; this names only the app.
            .addInterceptor { it.proceed(it.request().newBuilder().header("User-Agent", "Chaosglotze/${BuildConfig.VERSION_NAME}").build()) }
            .build()
    }
    val container by lazy {
        Container(
            MediaApi(http),
            Library(File(filesDir, "library.json")),
            ConfigStore(assets.open("conferences.json").bufferedReader().use { it.readText() }, File(filesDir, "conferences.json"), http),
        )
    }
    val updater by lazy { AppUpdater(this, BuildConfig.UPDATE_REPO, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME) }

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { container.config.refresh() }
    }

    override fun newImageLoader(context: PlatformContext) = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { http })) }
        // A TV has four slow cores; pictures must not take the ones that draw the interface.
        .decoderCoroutineContext(Dispatchers.Default.limitedParallelism(2))
        .crossfade(150)
        .build()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as GlotzeApp
        // At most once a day; the updater checks its stored time.
        app.updater.check(manual = false)
        setContent {
            GlotzeTheme {
                CompositionLocalProvider(LocalContainer provides app.container, LocalUpdateController provides app.updater) {
                    Shell(onLeave = ::finish)
                    // Never interrupt a running video.
                    if (!app.container.navigator.inPlayer) UpdateDialogHost()
                }
            }
        }
    }
}
