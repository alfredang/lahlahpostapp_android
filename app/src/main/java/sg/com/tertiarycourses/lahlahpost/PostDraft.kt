package sg.com.tertiarycourses.lahlahpost

import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class TikTokOptions(
    // TikTok requires that nothing here is chosen for the user.
    val privacy: String? = null,
    val allowComment: Boolean = false,
    val allowDuet: Boolean = false,
    val allowStitch: Boolean = false,
    val discloses: Boolean = false,
    val ownBrand: Boolean = false,
    val brandedContent: Boolean = false,
) {
    /** Why this can't go to TikTok yet, or null when it can. */
    fun problem(creator: TikTokCreator?): String? = when {
        creator == null -> "Waiting for your TikTok account details"
        privacy == null || privacy !in creator.privacyOptions -> "Choose who can watch on TikTok"
        discloses && !ownBrand && !brandedContent -> "Say what the TikTok video promotes"
        else -> null
    }

    // TikTok refuses paid partnerships that only the creator can see.
    fun withBranded(on: Boolean) = copy(brandedContent = on, privacy = if (on && privacy == "SELF_ONLY") null else privacy)
}

enum class Timing(val id: String, val label: String) { NOW("now", "Now"), SCHEDULE("schedule", "Schedule"), DRAFT("draft", "Draft") }

/** Everything the user chose for one post, and the rules for sending it. */
data class PostDraft(
    val networks: Set<Network> = emptySet(),
    val title: String = "",
    /** Used by every network that has no caption of its own. */
    val caption: String = "",
    val ownCaptions: Map<Network, String> = emptyMap(),
    val youtubePrivacy: String = "public",
    val tiktok: TikTokOptions = TikTokOptions(),
    val timing: Timing = Timing.NOW,
    val at: Instant = Instant.now().plus(1, ChronoUnit.HOURS),
) {
    val chosen get() = Network.entries.filter { it in networks }
    val isSplit get() = chosen.any { it in ownCaptions }
    fun captionFor(n: Network) = (ownCaptions[n] ?: caption).trim()

    /** The first thing standing in the way, in words for the user. */
    fun problem(videoSeconds: Double?, creator: TikTokCreator?, now: Instant = Instant.now()): String? {
        if (chosen.isEmpty()) return "Choose at least one channel"
        if (Network.YOUTUBE in networks && title.isBlank() && captionFor(Network.YOUTUBE).isEmpty()) return "Add a title for YouTube"
        if (Network.YOUTUBE in networks && title.trim().length > 100) return "The YouTube title is too long"
        chosen.filter { it != Network.YOUTUBE && captionFor(it).isEmpty() }.let { if (it.isNotEmpty()) return "Write a caption for ${names(it)}" }
        chosen.firstOrNull { captionFor(it).length > it.captionLimit }?.let { return "The ${it.captionLabel} is too long" }
        if (videoSeconds != null) {
            val long = chosen.filter { videoSeconds > (if (it == Network.TIKTOK) creator?.maxSeconds ?: it.maxSeconds else it.maxSeconds) }
            if (long.isNotEmpty()) return "This video is too long for ${names(long)}"
        }
        if (Network.TIKTOK in networks) tiktok.problem(creator)?.let { return it }
        if (timing == Timing.SCHEDULE && !at.isAfter(now)) return "Pick a time in the future"
        return null
    }

    /** The form fields POST /api/internal/posts expects. */
    fun fields(profileId: String, media: StoredMedia): Map<String, String> {
        val overrides = buildJsonObject {
            for (n in chosen) {
                // The caption stands alone here, so the title isn't repeated above it.
                if (n != Network.YOUTUBE) put("${n.id}_title", "")
                if (n in ownCaptions) put("${n.id}_description", captionFor(n))
            }
        }
        val options = buildJsonObject {
            if (Network.YOUTUBE in networks) put("youtube", buildJsonObject { put("privacy", youtubePrivacy) })
            if (Network.TIKTOK in networks) put("tiktok", buildJsonObject {
                tiktok.privacy?.let { put("privacy", it) }
                put("allowComment", tiktok.allowComment)
                put("allowDuet", tiktok.allowDuet)
                put("allowStitch", tiktok.allowStitch)
                put("brandOrganic", tiktok.discloses && tiktok.ownBrand)
                put("brandContent", tiktok.discloses && tiktok.brandedContent)
            })
        }
        val firstLine = captionFor(Network.YOUTUBE).lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        return buildMap {
            put("profileId", profileId)
            put("type", "video")
            put("title", title.trim().ifEmpty { firstLine.take(100) })
            put("description", caption.trim().ifEmpty { chosen.map(::captionFor).firstOrNull { it.isNotEmpty() }.orEmpty() })
            put("overrides", overrides.toString())
            put("platforms", JsonArray(chosen.map { JsonPrimitive(it.id) }).toString())
            put("stagedMedia", Json.encodeToString(listOf(media)))
            put("options", options.toString())
            put("mode", timing.id)
            put("background", "true")
            if (timing == Timing.SCHEDULE) put("scheduledAt", at.truncatedTo(ChronoUnit.SECONDS).toString())
        }
    }
}

enum class ImageChoice(val label: String) { NONE("None"), AI("AI image"), OWN("My own") }

/** One post in words, with or without an image, written separately for each network. */
data class SocialDraft(
    val networks: Set<Network> = emptySet(),
    val posts: Map<Network, String> = emptyMap(),
    val timing: Timing = Timing.NOW,
    val at: Instant = Instant.now().plus(1, ChronoUnit.HOURS),
) {
    val chosen get() = Mode.SOCIAL.networks.filter { it in networks }
    fun postFor(n: Network) = posts[n].orEmpty().trim()

    /** The first thing standing in the way, in words for the user. */
    fun problem(image: ImageChoice, picture: Picture, now: Instant = Instant.now()): String? {
        if (chosen.isEmpty()) return "Choose at least one channel"
        val wordless = chosen.filter { postFor(it).isEmpty() }
        if (wordless.size == chosen.size) return "Write your posts first"
        if (wordless.isNotEmpty()) return "Write a post for ${names(wordless)}"
        chosen.filter { postFor(it).length > it.captionLimit }.let { if (it.isNotEmpty()) return "Shorten the post for ${names(it)}" }
        if (image != ImageChoice.NONE && picture is Picture.Working) return if (image == ImageChoice.AI) "Making your image" else "Uploading your image"
        if (image != ImageChoice.NONE && picture !is Picture.Done) return if (image == ImageChoice.AI) "Make the image, or choose None" else "Add your image, or choose None"
        if (image == ImageChoice.NONE && Network.INSTAGRAM in networks) return "Instagram needs an image. Add one, or turn Instagram off"
        if (timing == Timing.SCHEDULE && !at.isAfter(now)) return "Pick a time in the future"
        return null
    }

    /** The form fields POST /api/internal/posts expects. */
    fun fields(profileId: String, media: StoredMedia?): Map<String, String> {
        val first = chosen.firstOrNull()?.let(::postFor).orEmpty()
        val overrides = buildJsonObject {
            for (n in chosen) {
                // The post stands alone, so the title isn't repeated above it.
                put("${n.id}_title", "")
                put("${n.id}_description", postFor(n))
            }
        }
        return buildMap {
            put("profileId", profileId)
            put("type", if (media == null) "text" else "photos")
            put("title", first.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty().take(100))
            put("description", first)
            put("overrides", overrides.toString())
            put("platforms", JsonArray(chosen.map { JsonPrimitive(it.id) }).toString())
            put("stagedMedia", Json.encodeToString(listOfNotNull(media)))
            put("mode", timing.id)
            put("background", "true")
            if (timing == Timing.SCHEDULE) put("scheduledAt", at.truncatedTo(ChronoUnit.SECONDS).toString())
        }
    }
}

private fun names(list: List<Network>) = list.map { it.label }.let {
    when (it.size) {
        1 -> it[0]
        2 -> "${it[0]} and ${it[1]}"
        else -> it.dropLast(1).joinToString(", ") + ", and ${it.last()}"
    }
}
