package sg.com.tertiarycourses.lahlahpost

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import sg.com.tertiarycourses.lahlahpost.ui.App
import sg.com.tertiarycourses.lahlahpost.ui.AppTheme

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // The whole activity follows the chosen theme: colours, status bar and window.
        ThemeChoice.saved(base).override?.let(::applyOverrideConfiguration)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        ThemeChoice.saved(this).tellSystem(this)
        // Launch options for development; Dev answers null for everything in release builds.
        val server = Api.server(Dev.server(intent))
        val store = SessionStore(this, server.host)
        if (Dev.reset(intent) && savedInstanceState == null) store.token = null
        model.start(Api(store, server, Dev.demo(intent)))
        if (savedInstanceState == null) Dev.video(intent)?.let(model::take)
        answer(intent)
        setContent { AppTheme { App(model) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        answer(intent)
    }

    private fun answer(intent: Intent) {
        val uri = intent.data?.takeIf { it.scheme == "lahlahpost" } ?: return
        intent.data = null
        model.connectReturned(uri)
    }

    override fun onResume() {
        super.onResume()
        // Closing the sign-in page sends no answer, but the channel may be connected all the same.
        if (model.connecting != null && left) model.connectReturned(null)
        left = false
    }

    override fun onStop() {
        super.onStop()
        left = true
    }

    private var left = false
}
