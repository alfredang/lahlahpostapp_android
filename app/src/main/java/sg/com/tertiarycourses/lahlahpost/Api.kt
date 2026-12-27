package sg.com.tertiarycourses.lahlahpost

import android.content.Context
import android.net.Uri
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import okio.source

/** A failure with words the user can act on. */
open class ApiException(message: String) : Exception(message)
class SignedOutException : ApiException("Please sign in again.")

/** The session, in this app's private storage, which backup leaves out. */
class SessionStore(context: Context, server: String) {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val key = "token@$server"
    var token: String?
        get() = prefs.getString(key, null)
        set(value) = prefs.edit().run { if (value == null) remove(key) else putString(key, value) }.apply()
}

class Api(private val store: SessionStore, private val server: HttpUrl, demo: Interceptor? = null) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .cookieJar(CookieJar.NO_COOKIES)
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).writeTimeout(120, TimeUnit.SECONDS)
        .apply { demo?.let(::addInterceptor) }
        .build()

    val isSignedIn get() = store.token != null
    fun forget() { store.token = null }

    suspend fun requestCode(email: String) { send("POST", "api/auth/request-otp", body = body { put("email", email) }) }
    suspend fun verify(email: String, code: String) { send("POST", "api/auth/verify-otp", body = body { put("email", email); put("code", code) }) }
    suspend fun logIn(email: String, password: String) { send("POST", "api/auth/login", body = body { put("email", email); put("password", password) }) }

    suspend fun account(): AccountInfo = get("api/internal/profiles")
    suspend fun createProfile(name: String) { send("POST", "api/internal/profiles", body = body { put("name", name) }) }
    suspend fun disconnect(channelId: String) { send("DELETE", "api/internal/social-accounts", mapOf("id" to channelId)) }
    /** Finishes a Facebook connection by saying which Page to post to. */
    suspend fun choosePage(channelId: String, pageId: String) { send("PATCH", "api/internal/social-accounts", body = body { put("id", channelId); put("pageId", pageId) }) }
    suspend fun deleteAccount() { send("DELETE", "api/internal/account") }

    suspend fun connectUrl(n: Network, profile: Profile): Uri {
        @Serializable data class R(val token: String)
        val token = decode<R>(send("POST", "api/internal/share-link", body = body { put("username", profile.name) })).token
        return Uri.parse(url("api/auth/${n.id}", mapOf("connect_token" to token, "app" to "1")).toString())
    }

    suspend fun tiktokCreator(profileId: String): TikTokCreator {
        @Serializable data class R(val creator: TikTokCreator)
        return get<R>("api/internal/tiktok/creator", mapOf("profileId" to profileId)).creator
    }

    suspend fun write(topic: String, networks: List<Network>): WrittenCopy = decode(send("POST", "api/internal/copy", body = body {
        put("topic", topic)
        put("networks", JsonArray(networks.map { JsonPrimitive(it.id) }))
    }))

    /** A post for each network, and an idea for the image. */
    suspend fun writeSocial(topic: String): WrittenPosts = decode(send("POST", "api/internal/social-copy", body = body { put("topic", topic) }))

    /** Whether the server can make images. */
    suspend fun imagesReady(): Boolean {
        @Serializable data class R(val ready: Boolean)
        return get<R>("api/internal/image").ready
    }

    suspend fun makeImage(prompt: String): MadeImage = decode(send("POST", "api/internal/image", body = body { put("prompt", prompt) }))

    /** A file behind one of the server's signed links. */
    suspend fun file(link: String): ByteArray {
        val url = server.resolve(link) ?: throw ApiException("That file's link doesn't work.")
        return sendRequest(Request.Builder().url(url).build(), signIn = false)
    }

    suspend fun uploadPhoto(name: String, jpeg: ByteArray): StoredMedia {
        @Serializable data class R(val media: StoredMedia)
        return decode<R>(send("POST", "api/internal/media/stream", mapOf("name" to name), jpeg.toRequestBody("application/octet-stream".toMediaType()))).media
    }

    suspend fun upload(context: Context, video: PickedVideo, progress: (Float) -> Unit): StoredMedia {
        @Serializable data class R(val media: StoredMedia)
        val stream = object : RequestBody() {
            override fun contentType() = "application/octet-stream".toMediaType()
            override fun contentLength() = video.size
            override fun writeTo(sink: BufferedSink) {
                val input = context.contentResolver.openInputStream(video.uri) ?: throw IOException("The video is no longer there")
                input.source().use { src ->
                    var sent = 0L
                    while (true) {
                        val n = src.read(sink.buffer, 256 * 1024L)
                        if (n < 0) break
                        sink.emitCompleteSegments()
                        sent += n
                        if (video.size > 0) progress((sent.toFloat() / video.size).coerceAtMost(1f))
                    }
                }
            }
        }
        return decode<R>(send("POST", "api/internal/media/stream", mapOf("name" to video.name), stream)).media
    }

    /** Returns the new post's request id. */
    suspend fun create(fields: Map<String, String>): String {
        @Serializable data class R(val requestId: String)
        val form = MultipartBody.Builder().setType(MultipartBody.FORM).apply { fields.forEach { (k, v) -> addFormDataPart(k, v) } }.build()
        return decode<R>(send("POST", "api/internal/posts", body = form)).requestId
    }

    suspend fun posts(): List<Post> {
        @Serializable data class R(val posts: List<Post>)
        return get<R>("api/internal/posts").posts
    }

    suspend fun post(id: String): Post {
        @Serializable data class R(val post: Post)
        return get<R>("api/internal/posts", mapOf("requestId" to id)).post
    }

    suspend fun publishNow(id: String) = act("publish-now", id)
    suspend fun retry(id: String) = act("retry", id)
    suspend fun delete(id: String) { send("DELETE", "api/internal/posts", mapOf("requestId" to id)) }
    private suspend fun act(action: String, id: String) {
        send("PATCH", "api/internal/posts", body = body { put("requestId", id); put("action", action); put("background", true) })
    }

    // Plumbing

    private fun body(build: JsonObjectBuilder.() -> Unit): RequestBody =
        buildJsonObject(build).let(JsonObject::toString).toRequestBody("application/json".toMediaType())

    private fun url(path: String, query: Map<String, String> = emptyMap()) =
        server.newBuilder().addPathSegments(path).apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }.build()

    private suspend inline fun <reified T> get(path: String, query: Map<String, String> = emptyMap()): T = decode(send("GET", path, query))

    private inline fun <reified T> decode(text: String): T = try {
        json.decodeFromString<T>(text)
    } catch (e: IllegalArgumentException) {
        throw ApiException("LahLah Post sent an answer this version doesn't understand. Update the app and try again.")
    }

    private suspend fun send(method: String, path: String, query: Map<String, String> = emptyMap(), body: RequestBody? = null): String {
        val request = Request.Builder().url(url(path, query)).method(method, body)
            .apply { store.token?.let { header("Cookie", "sp_session=$it") } }.build()
        return sendRequest(request, signIn = path.startsWith("api/auth/")).decodeToString()
    }

    private suspend fun sendRequest(request: Request, signIn: Boolean): ByteArray =
        withContext(Dispatchers.IO) {
            val (response, bytes) = try {
                val r = client.newCall(request).await()
                r to r.use { it.body?.bytes() ?: ByteArray(0) }
            } catch (e: IOException) {
                throw ApiException("Can't reach LahLah Post. Check your connection and try again.")
            }
            if (response.isSuccessful) {
                if (signIn) response.headers("Set-Cookie").firstNotNullOfOrNull(::sessionToken)?.let { store.token = it }
                return@withContext bytes
            }
            if (response.code == 401 && !signIn) throw SignedOutException()
            @Serializable data class E(val error: String? = null)
            val error = runCatching { json.decodeFromString<E>(bytes.decodeToString()).error }.getOrNull()
            throw ApiException(forPhone(error) ?: "LahLah Post had a problem (${response.code}). Try again in a moment.")
        }

    companion object {
        fun sessionToken(header: String): String? = Regex("sp_session=([^;,\\s]+)").find(header)?.groupValues?.get(1)

        /** Server messages are written for the website; plans and the Users page aren't in the app. */
        fun forPhone(text: String?): String? = text?.takeIf { it.isNotEmpty() }
            ?.replace(Regex("\\s*Upgrade[^.]*\\."), "")?.replace("on the Users page", "in the Account tab")

        fun server(override: String?) = (override ?: "https://socialmediapost.tertiaryinfotech.com").toHttpUrl()
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { c ->
    c.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) = c.resume(response)
        override fun onFailure(call: Call, e: IOException) { if (!c.isCancelled) c.resumeWithException(e) }
    })
}
