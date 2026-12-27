package sg.com.tertiarycourses.lahlahpost

import android.content.Intent
import android.net.Uri
import okhttp3.Interceptor

/** Release builds take no launch options. */
@Suppress("UNUSED_PARAMETER")
object Dev {
    fun server(intent: Intent): String? = null
    fun reset(intent: Intent) = false
    fun video(intent: Intent): Uri? = null
    fun demo(intent: Intent): Interceptor? = null
}
