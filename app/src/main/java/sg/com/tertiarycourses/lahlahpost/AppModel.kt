package sg.com.tertiarycourses.lahlahpost

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

enum class Phase { LOADING, SIGNED_OUT, OFFLINE, SIGNED_IN }
enum class Tab(val label: String) { POST("Post"), HISTORY("History"), ACCOUNT("Account") }

sealed interface Upload {
    data object None : Upload
    data class Running(val progress: Float) : Upload
    data object Done : Upload
    data class Failed(val message: String) : Upload
}

class AppModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    lateinit var api: Api private set

    var phase by mutableStateOf(Phase.LOADING); private set
    var info by mutableStateOf<AccountInfo?>(null); private set
    var tab by mutableStateOf(Tab.POST)
    /** Something went wrong and the user should know. */
    var error by mutableStateOf<String?>(null)
    var signInNotice by mutableStateOf<String?>(null); private set
    private var profileId by mutableStateOf(prefs.getString("profileId", null))
    val profile get() = info?.profiles?.let { all -> all.firstOrNull { it.id == profileId } ?: all.firstOrNull() }

    // The post being made
    var draft by mutableStateOf(PostDraft())
    var video by mutableStateOf<PickedVideo?>(null); private set
    var readingVideo by mutableStateOf(false); private set
    var upload by mutableStateOf<Upload>(Upload.None); private set
    var creator by mutableStateOf<TikTokCreator?>(null); private set
    var creatorError by mutableStateOf<String?>(null); private set
    var titleIdeas by mutableStateOf(emptyList<String>()); private set
    var copyNote by mutableStateOf<String?>(null); private set
    var sending by mutableStateOf(false); private set
    var sent by mutableStateOf<Post?>(null)
    private var uploading: Deferred<StoredMedia>? = null

    /** The network whose sign-in page is open. */
    var connecting by mutableStateOf<Network?>(null); private set

    // Which kind of post
    var mode by mutableStateOf(Mode.VIDEO)
    val social = SocialComposer(this, viewModelScope)

    /** The Facebook connection waiting for the user to pick a Page. */
    var choosingPage by mutableStateOf<Channel?>(null)

    // Session

    fun start(api: Api) {
        if (this::api.isInitialized) return
        this.api = api
        load()
    }

    fun load() {
        if (!api.isSignedIn) { phase = Phase.SIGNED_OUT; return }
        phase = Phase.LOADING
        viewModelScope.launch {
            try { refresh(); phase = Phase.SIGNED_IN } catch (e: SignedOutException) { expire() } catch (e: ApiException) { phase = Phase.OFFLINE }
        }
    }

    suspend fun signedIn() {
        refresh()
        signInNotice = null
        tab = Tab.POST
        phase = Phase.SIGNED_IN
    }

    suspend fun refresh() {
        var fresh = api.account()
        if (fresh.profiles.isEmpty()) {
            // The website groups accounts in profiles; a phone user needs just one.
            api.createProfile("My-channels")
            fresh = api.account()
        }
        val before = profile
        info = fresh
        use(before, profile)
    }

    fun choose(p: Profile) {
        val before = profile
        profileId = p.id
        prefs.edit().putString("profileId", p.id).apply()
        use(before, p)
    }

    private fun use(before: Profile?, now: Profile?) {
        val changed = before?.id != now?.id
        val ready = now?.connected.orEmpty()
        // A channel that was just connected is almost certainly wanted.
        val fresh = ready - before?.connected.orEmpty()
        val networks = if (changed) ready intersect Mode.VIDEO.networks.toSet() else (draft.networks intersect ready) + (fresh intersect Mode.VIDEO.networks.toSet())
        social.use(ready, fresh, changed)
        val resetTikTok = changed || Network.TIKTOK !in ready
        draft = draft.copy(networks = networks, tiktok = if (resetTikTok) TikTokOptions() else draft.tiktok)
        if (resetTikTok) creator = null
    }

    /** Runs an action; a dead session goes to the sign-in screen. Returns the message to show. */
    suspend fun attempt(work: suspend () -> Unit): String? = try {
        work(); null
    } catch (e: SignedOutException) {
        expire(); null
    } catch (e: ApiException) {
        e.message
    }

    fun run(done: () -> Unit = {}, work: suspend () -> Unit) {
        viewModelScope.launch { attempt(work)?.let { error = it }; done() }
    }

    fun signOut() {
        api.forget()
        info = null
        profileId = null
        prefs.edit().clear().apply()
        clearPost()
        draft = PostDraft()
        creator = null
        social.clear()
        mode = Mode.VIDEO
        choosingPage = null
        phase = Phase.SIGNED_OUT
    }

    private fun expire() {
        signOut()
        signInNotice = "You've been signed out. Sign in to carry on."
    }

    // Channels

    fun connect(n: Network, open: (Uri) -> Unit) {
        val p = profile ?: return
        connecting = n
        run {
            try { open(api.connectUrl(n, p)) } catch (e: ApiException) { connecting = null; throw e }
        }
    }

    /** The sign-in page came back: with an answer, or null when the user just closed it. */
    fun connectReturned(answer: Uri?) {
        val n = Network.of(answer?.getQueryParameter("platform")) ?: connecting ?: return
        connecting = null
        if (phase != Phase.SIGNED_IN) return
        run {
            refresh()
            choosingPage = profile?.channel(n)?.takeIf { it.needsPage }
            if (answer != null) n.connectProblem(answer.getQueryParameter("status"))?.let { throw ApiException(it) }
        }
    }

    suspend fun choosePage(c: Channel, pageId: String) {
        api.choosePage(c.id, pageId)
        refresh()
        choosingPage = null
    }

    fun loadCreator() {
        val id = profile?.id ?: return
        creatorError = null
        viewModelScope.launch { creatorError = attempt { creator = api.tiktokCreator(id) } }
    }

    // Video

    fun take(uri: Uri) {
        removeVideo()
        readingVideo = true
        viewModelScope.launch {
            val v = PickedVideo.read(getApplication(), uri)
            readingVideo = false
            when {
                v == null -> upload = Upload.Failed("That video couldn't be opened. Try another one.")
                v.size > PickedVideo.MAX_BYTES -> upload = Upload.Failed("That video is over 1 GB. Choose a smaller one.")
                else -> { video = v; startUpload() }
            }
        }
    }

    fun startUpload() {
        val v = video ?: return
        upload = Upload.Running(0f)
        val job = viewModelScope.async(kotlinx.coroutines.SupervisorJob()) {
            var shown = 0f
            api.upload(getApplication(), v) { p ->
                if (p - shown >= 0.01f) { shown = p; viewModelScope.launch { if (video == v && upload is Upload.Running) upload = Upload.Running(p) } }
            }
        }
        uploading = job
        viewModelScope.launch {
            try {
                job.await()
                if (video == v) upload = Upload.Done
            } catch (e: CancellationException) {
                // Replaced or removed by the user.
            } catch (e: SignedOutException) {
                expire()
            } catch (e: ApiException) {
                if (video == v) upload = Upload.Failed(e.message!!)
            }
        }
    }

    fun removeVideo() {
        uploading?.cancel()
        uploading = null
        video = null
        upload = Upload.None
    }

    // Words

    suspend fun write(topic: String) {
        val main = Mode.VIDEO.networks
        val w = api.write(topic, draft.chosen.filter { it in main })
        // The other channels have no version of their own, so they start from the closest one.
        val closest = listOf(Network.INSTAGRAM, Network.TIKTOK, Network.YOUTUBE).firstNotNullOfOrNull { w.copy[it.id]?.caption }
        draft = draft.copy(
            ownCaptions = draft.ownCaptions + draft.chosen.mapNotNull { n -> (w.copy[n.id]?.caption ?: closest.takeIf { n !in main })?.let { n to it } },
            title = w.copy[Network.YOUTUBE.id]?.title ?: draft.title,
        )
        titleIdeas = w.titleOptions
        copyNote = w.note
    }

    fun splitCaptions() { draft = draft.copy(ownCaptions = draft.chosen.associateWith { draft.ownCaptions[it] ?: draft.caption }) }
    fun shareCaption() {
        draft = draft.copy(caption = draft.caption.ifBlank { draft.chosen.map(draft::captionFor).firstOrNull { it.isNotEmpty() }.orEmpty() }, ownCaptions = emptyMap())
    }

    // Sending

    val problem: String?
        get() = when {
            video == null -> "Add a video"
            upload is Upload.Failed -> "The video didn't upload. Try again."
            else -> draft.problem(video?.seconds, creator)
        }

    fun send() {
        val p = profile ?: return
        val file = uploading ?: return
        if (problem != null) return
        deliver {
            val media = try { file.await() } catch (e: CancellationException) { return@deliver null }
            // The wait may have been long; a chosen time can pass meanwhile.
            draft.problem(video?.seconds, creator)?.let { throw ApiException(it) }
            Delivery(draft.fields(p.id, media), draft.timing, draft.chosen)
        }
    }

    class Delivery(val fields: Map<String, String>, val timing: Timing, val networks: List<Network>)

    /** Sends a post and shows how it is getting on. */
    fun deliver(prepare: suspend () -> Delivery?) {
        if (sending) return
        sending = true
        run(done = { sending = false }) {
            val d = prepare() ?: return@run
            val id = api.create(d.fields)
            sent = try { api.post(id) } catch (e: ApiException) {
                // It is posted; only reading it back failed.
                val status = when (d.timing) { Timing.NOW -> "publishing"; Timing.DRAFT -> "draft"; Timing.SCHEDULE -> "scheduled" }
                Post(id, status, d.fields["title"].orEmpty(), null, "", d.networks.associate { it.id to PostResult("pending") })
            }
        }
    }

    fun startAnother() {
        if (mode == Mode.SOCIAL) { sent = null; social.startAnother(); return }
        val networks = draft.networks
        clearPost()
        draft = PostDraft(networks = networks)
    }

    private fun clearPost() {
        removeVideo()
        titleIdeas = emptyList()
        copyNote = null
        sent = null
    }
}
