package sg.com.tertiarycourses.lahlahpost

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class Network(val id: String, val label: String, val captionLimit: Int, val maxSeconds: Double, val icon: Int) {
    // Same limits as the server's platform list.
    YOUTUBE("youtube", "YouTube", 5000, 43_200.0, R.drawable.youtube),
    TIKTOK("tiktok", "TikTok", 2200, 600.0, R.drawable.tiktok),
    INSTAGRAM("instagram", "Instagram", 2200, 900.0, R.drawable.instagram),
    FACEBOOK("facebook", "Facebook", 63_206, 14_400.0, R.drawable.facebook),
    LINKEDIN("linkedin", "LinkedIn", 3000, 600.0, R.drawable.linkedin);

    val captionLabel get() = if (this == YOUTUBE) "YouTube description" else "$label caption"

    /** What to tell the user when the sign-in page comes back; null when it worked. */
    fun connectProblem(status: String?): String? = when (status) {
        // Facebook still needs its Page chosen, which the app asks for next.
        "connected", "select-page", "enter-page-id" -> null
        "no-pages" -> "That Facebook login doesn't manage a Page. LahLah Post posts to Pages, not to personal profiles."
        "denied" -> "$label wasn't connected because permission wasn't given."
        "not-configured" -> "$label isn't available on LahLah Post yet."
        "invalid-state" -> "That took too long. Try connecting $label again."
        else -> if (this == INSTAGRAM) "Instagram didn't connect. You need a professional account: in Instagram, open Settings, then Account type."
        else "$label didn't connect. Try again."
    }

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id }
        fun nameOf(id: String) = of(id)?.label ?: id.replaceFirstChar(Char::uppercase)
    }
}

/** The two kinds of post the app makes, each with the channels it is meant for. */
enum class Mode(val label: String, val networks: List<Network>) {
    VIDEO("Video marketing", listOf(Network.YOUTUBE, Network.TIKTOK, Network.INSTAGRAM)),
    SOCIAL("Social marketing", listOf(Network.FACEBOOK, Network.LINKEDIN, Network.INSTAGRAM));

    /** Channels that also take this kind of post, offered once they are connected. */
    val extras get() = if (this == VIDEO) listOf(Network.FACEBOOK, Network.LINKEDIN) else emptyList()
}

@Serializable data class FacebookPage(val id: String, val name: String)

@Serializable data class Channel(val id: String, val platform: String, val handle: String, val status: String, val pages: List<FacebookPage> = emptyList()) {
    val isConnected get() = status == "connected"
    /** Facebook signed in, but the user hasn't said which Page to post to. */
    val needsPage get() = status == "pending_page"
}

@Serializable data class Profile(val id: String, val name: String, val accounts: List<Channel>) {
    fun channel(n: Network) = accounts.firstOrNull { it.platform == n.id }
    val connected get() = Network.entries.filter { channel(it)?.isConnected == true }.toSet()
}

@Serializable data class AccountInfo(val email: String, val profiles: List<Profile>)

/** The server's reference to an uploaded file, sent back as it came. */
@Serializable data class StoredMedia(val path: String, val name: String, val size: Long, val mime: String)

@Serializable data class PostResult(val status: String, val url: String? = null, val error: String? = null) {
    val isWorking get() = status == "publishing" || status == "pending"
}

@Serializable data class Post(
    @SerialName("request_id") val id: String,
    val status: String,
    val title: String,
    @SerialName("scheduled_date") val scheduledDate: String? = null,
    @SerialName("created_at") val createdAt: String,
    val results: Map<String, PostResult>,
) {
    /** The app's own networks first, then anything posted from the website. */
    val orderedResults
        get() = results.entries.sortedWith(compareBy({ Network.of(it.key)?.ordinal ?: 99 }, { it.key })).map { it.key to it.value }

    val heading
        get() = when (status) {
            "draft" -> "Draft saved"
            "scheduled" -> "Scheduled"
            "published" -> "Posted"
            "partial" -> "Posted to ${results.values.count { it.status == "published" }} of ${results.size} channels"
            "failed" -> "Not posted"
            else -> "Publishing"
        }
}

@Serializable data class TikTokCreator(
    val nickname: String,
    val username: String? = null,
    val privacyOptions: List<String>,
    val commentDisabled: Boolean,
    val duetDisabled: Boolean,
    val stitchDisabled: Boolean,
    val maxSeconds: Double? = null,
)

@Serializable data class WrittenCopy(
    val note: String? = null,
    @SerialName("title_options") val titleOptions: List<String> = emptyList(),
    val copy: Map<String, Item>,
) {
    @Serializable data class Item(val title: String? = null, val caption: String)
}

@Serializable data class WrittenPosts(
    val note: String? = null,
    val copy: Map<String, WrittenCopy.Item>,
    @SerialName("image_prompt") val imagePrompt: String = "",
)

@Serializable data class MadeImage(val media: StoredMedia, val url: String)

fun privacyLabel(value: String) = when (value) {
    "public" -> "Public"
    "unlisted" -> "Unlisted"
    "private" -> "Private"
    "PUBLIC_TO_EVERYONE" -> "Everyone"
    "MUTUAL_FOLLOW_FRIENDS" -> "Friends"
    "FOLLOWER_OF_CREATOR" -> "Followers"
    "SELF_ONLY" -> "Only me"
    else -> value
}
