package sg.com.tertiarycourses.lahlahpost

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.time.Instant
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.blackholeSink
import okio.buffer

/** Launch options for debug builds: --es server URL, --ez reset true, --es video URI, --ez demo true. */
object Dev {
    fun server(intent: Intent): String? = intent.getStringExtra("server")
    fun reset(intent: Intent) = intent.getBooleanExtra("reset", false)
    fun video(intent: Intent): Uri? = intent.getStringExtra("video")?.let(Uri::parse)
    fun demo(intent: Intent): Interceptor? = if (intent.getBooleanExtra("demo", false)) DemoServer() else null
}

/** Answers the app's requests from memory, for UI tests and screenshots. */
private class DemoServer : Interceptor {
    private var polls = 0
    private var page: String? = null
    private var sentTitle = ""
    private var sentTo = emptyList<String>()
    private val gone = mutableSetOf<String>()
    private val posts = mutableListOf(
        post("p1", "How to feed a sourdough starter", "published", -86_400),
        post("p2", "Three knife cuts every cook needs", "scheduled", -3_600, 72_000),
    )

    private fun post(id: String, title: String, status: String, age: Long, at: Long? = null, to: List<String> = listOf("youtube", "tiktok", "instagram")): Pair<String, String> {
        val r = if (status == "published") """{"status":"published","url":"https://example.com"}""" else """{"status":"pending"}"""
        val date = at?.let { "\"${Instant.now().plusSeconds(it)}\"" }
        return id to """{"request_id":"$id","status":"$status","title":"$title","created_at":"${Instant.now().plusSeconds(age)}","scheduled_date":$date,"results":{${to.joinToString(",") { "\"$it\":$r" }}}}"""
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val sending = request.method == "POST" && request.url.encodedPath == "/api/internal/posts"
        if (sending) read(Buffer().also { request.body!!.writeTo(it) }.readUtf8())
        else request.body?.let { b -> blackholeSink().buffer().use(b::writeTo) }
        if (request.url.encodedPath.startsWith("/api/media/")) return Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body(picture().toResponseBody("image/jpeg".toMediaType())).build()
        val body = synchronized(this) { answer(request) }
        return Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .apply { if (request.url.encodedPath.startsWith("/api/auth/")) header("Set-Cookie", "sp_session=demo; Path=/; HttpOnly") }
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }

    /** The title and channels from the posted form. */
    private fun read(form: String) {
        fun field(name: String) = Regex("name=\"$name\"\r\n(?:[^\r\n]+\r\n)*\r\n(.*?)\r\n--", RegexOption.DOT_MATCHES_ALL).find(form)?.groupValues?.get(1).orEmpty()
        sentTitle = field("title").replace("\"", "'")
        sentTo = Regex("[a-z]+").findAll(field("platforms")).map { it.value }.toList()
    }

    /** A bowl on a table, in place of an AI image. */
    private fun picture(): ByteArray {
        val b = Bitmap.createBitmap(1024, 1280, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        Canvas(b).run {
            drawColor(0xFFE9D8C3.toInt())
            drawRect(0f, 860f, 1024f, 1280f, p.apply { color = 0xFF9C6B45.toInt() })
            drawArc(212f, 400f, 812f, 1000f, 0f, 180f, true, p.apply { color = 0xFF2F6DF6.toInt() })
            drawOval(212f, 650f, 812f, 750f, p.apply { color = 0xFF1B46A8.toInt() })
        }
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    private fun answer(r: Request): String {
        val id = r.url.queryParameter("requestId")
        return when ("${r.method} ${r.url.encodedPath}") {
            "GET /api/internal/profiles" -> {
                val accounts = listOf(Triple("c1", "youtube", "Sunny Side Kitchen"), Triple("c2", "tiktok", "sunnysidekitchen"), Triple("c3", "instagram", "sunnysidekitchen"), Triple("c4", "linkedin", "Sunny Side Kitchen"), Triple("c5", "facebook", page ?: "Facebook"))
                    .filter { it.first !in gone }.joinToString(",") {
                        val status = if (it.second == "facebook" && page == null) """"pending_page","pages":[{"id":"g1","name":"Sunny Side Kitchen"},{"id":"g2","name":"Sunny Side Bakes"}]""" else "\"connected\""
                        """{"id":"${it.first}","platform":"${it.second}","handle":"${it.third}","status":$status}"""
                    }
                """{"email":"sunny@example.com","profiles":[{"id":"d1","name":"My-channels","accounts":[$accounts]}]}"""
            }
            "DELETE /api/internal/social-accounts" -> { gone += r.url.queryParameter("id").orEmpty(); "{}" }
            "PATCH /api/internal/social-accounts" -> { page = "Sunny Side Kitchen"; "{}" }
            "GET /api/internal/image" -> """{"ready":true}"""
            "POST /api/internal/image" -> """{"media":{"path":"i","name":"image.jpg","size":1,"mime":"image/jpeg"},"url":"/api/media/i?exp=1&sig=x"}"""
            "POST /api/internal/social-copy" -> """{"image_prompt":"A hand-thrown blue bowl on a wooden table in morning light","copy":{
                "facebook":{"caption":"We're opening the studio on Saturdays. Our beginners' pottery class starts on 6 February, with eight places and all the clay and firing included.\n\nWhat would you make first?"},
                "linkedin":{"caption":"Most people haven't worked with clay since school.\n\nOn 6 February we start a Saturday pottery class for beginners. It has eight places, and clay and firing are included.\n\nWho on your team would enjoy it?\n\n#pottery #teamactivities #craft"},
                "instagram":{"caption":"Your first bowl starts here.\n\nBeginners' pottery, Saturdays from 6 February. Eight places, clay and firing included.\n\nWho are you bringing?\n\n#pottery #potteryclass #beginnerpottery"}}}"""
            "GET /api/internal/tiktok/creator" -> """{"creator":{"nickname":"Sunny Side Kitchen","username":"sunnysidekitchen","privacyOptions":["PUBLIC_TO_EVERYONE","MUTUAL_FOLLOW_FRIENDS","SELF_ONLY"],"commentDisabled":false,"duetDisabled":false,"stitchDisabled":true,"maxSeconds":600}}"""
            "POST /api/internal/media/stream" -> """{"media":{"path":"k","name":"clip.mp4","size":1,"mime":"video/mp4"}}"""
            "POST /api/internal/copy" -> """{"title_options":["Keep Your Sourdough Starter Alive on Holiday","Going Away? Do This to Your Starter First"],"copy":{
                "youtube":{"title":"Keep Your Sourdough Starter Alive on Holiday","caption":"Going away for a week? Dry your sourdough starter on baking paper and it will keep for months.\n\n#sourdough #sourdoughstarter #breadbaking"},
                "tiktok":{"caption":"Your starter can survive your holiday 🍞 Dry it, jar it, go. #sourdough #sourdoughstarter #bakingtips"},
                "instagram":{"caption":"Off on holiday? Your starter will be fine 🍞\n\nSpread it thin, let it dry, keep the flakes in a jar.\n\nWhat's your starter called?\n\n#sourdough #sourdoughstarter #homebaker"}}}"""
            "POST /api/internal/posts" -> {
                polls = 0
                posts.add(0, post("new", sentTitle, "publishing", 0, to = sentTo))
                """{"requestId":"new"}"""
            }
            "GET /api/internal/posts" -> if (id == null) """{"posts":[${posts.joinToString(",") { it.second }}]}""" else {
                if (id == "new" && ++polls > 2) posts[0] = post("new", sentTitle, "published", 0, to = sentTo)
                """{"post":${posts.first { it.first == id }.second}}"""
            }
            "DELETE /api/internal/posts" -> { posts.removeAll { it.first == id }; "{}" }
            else -> "{}"
        }
    }
}
