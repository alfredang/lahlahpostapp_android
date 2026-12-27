package sg.com.tertiarycourses.lahlahpost

import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PostDraftTest {
    private val creator = TikTokCreator("A", null, listOf("PUBLIC_TO_EVERYONE", "SELF_ONLY"), false, false, false, 60.0)
    private val media = StoredMedia("k.mp4", "a.mp4", 5, "video/mp4")
    private fun json(s: String?) = Json.parseToJsonElement(s!!).jsonObject

    @Test fun problemsComeInOrder() {
        var d = PostDraft()
        assertEquals("Choose at least one channel", d.problem(5.0, null))
        d = d.copy(networks = setOf(Network.YOUTUBE, Network.INSTAGRAM))
        assertEquals("Add a title for YouTube", d.problem(5.0, null))
        d = d.copy(title = "T")
        assertEquals("Write a caption for Instagram", d.problem(5.0, null))
        d = d.copy(caption = "Hi")
        assertNull(d.problem(5.0, null))
        assertEquals("This video is too long for Instagram", d.problem(1000.0, null))
        assertEquals("The YouTube title is too long", d.copy(title = "x".repeat(101)).problem(5.0, null))
    }

    @Test fun tiktokNeedsChoicesAndItsOwnLengthLimit() {
        var d = PostDraft(networks = setOf(Network.TIKTOK), caption = "Hi")
        assertEquals("Waiting for your TikTok account details", d.problem(5.0, null))
        assertEquals("Choose who can watch on TikTok", d.problem(5.0, creator))
        d = d.copy(tiktok = d.tiktok.copy(privacy = "SELF_ONLY"))
        assertNull(d.problem(5.0, creator))
        assertEquals("This video is too long for TikTok", d.problem(61.0, creator))
        d = d.copy(tiktok = d.tiktok.copy(discloses = true))
        assertEquals("Say what the TikTok video promotes", d.problem(5.0, creator))
        assertNull("paid partnerships can't be Only me", d.tiktok.withBranded(true).privacy)
    }

    @Test fun pastScheduleIsRefused() {
        val d = PostDraft(setOf(Network.INSTAGRAM), caption = "Hi", timing = Timing.SCHEDULE, at = Instant.now().minusSeconds(1))
        assertEquals("Pick a time in the future", d.problem(5.0, null))
    }

    @Test fun oneCaptionIsNotRepeatedUnderATitle() {
        val f = PostDraft(setOf(Network.YOUTUBE, Network.INSTAGRAM), "Title", "Cap #tag").fields("p", media)
        assertEquals("Title", f["title"])
        assertEquals("Cap #tag", f["description"])
        assertEquals("""{"instagram_title":""}""", f["overrides"])
        assertEquals("""["youtube","instagram"]""", f["platforms"])
        assertNull(f["scheduledAt"])
        assertNull(json(f["options"])["tiktok"])
    }

    @Test fun ownCaptionsAndSchedule() {
        val f = PostDraft(
            setOf(Network.YOUTUBE, Network.TIKTOK), ownCaptions = mapOf(Network.YOUTUBE to "First line\nMore", Network.TIKTOK to "Tok"),
            tiktok = TikTokOptions("PUBLIC_TO_EVERYONE", ownBrand = true), // ticked, then disclosure turned off
            timing = Timing.SCHEDULE, at = Instant.ofEpochSecond(1_800_000_000),
        ).fields("p", media)
        assertEquals("First line", f["title"])
        assertEquals("Tok", json(f["overrides"])["tiktok_description"]!!.jsonPrimitive.content)
        val tk = json(f["options"])["tiktok"]!!.jsonObject
        assertEquals("PUBLIC_TO_EVERYONE", tk["privacy"]!!.jsonPrimitive.content)
        assertFalse(tk["brandOrganic"]!!.jsonPrimitive.boolean)
        assertEquals("2027-01-15T08:00:00Z", f["scheduledAt"])
    }

    @Test fun captionForAnUnselectedChannelDoesNotSplitTheForm() =
        assertFalse(PostDraft(setOf(Network.YOUTUBE), ownCaptions = mapOf(Network.TIKTOK to "x")).isSplit)

    private val picture = Picture.Done(media, null)

    @Test fun socialProblemsComeInOrder() {
        var d = SocialDraft()
        assertEquals("Choose at least one channel", d.problem(ImageChoice.NONE, Picture.None))
        d = d.copy(networks = setOf(Network.INSTAGRAM, Network.FACEBOOK))
        assertEquals("Write your posts first", d.problem(ImageChoice.NONE, Picture.None))
        d = d.copy(posts = mapOf(Network.FACEBOOK to "Hi", Network.INSTAGRAM to " "))
        assertEquals("Write a post for Instagram", d.problem(ImageChoice.NONE, Picture.None))
        d = d.copy(posts = mapOf(Network.FACEBOOK to "Hi", Network.INSTAGRAM to "x".repeat(2201)))
        assertEquals("Shorten the post for Instagram", d.problem(ImageChoice.NONE, Picture.None))
        d = d.copy(posts = mapOf(Network.FACEBOOK to "Hi", Network.INSTAGRAM to "Hi"))
        assertEquals("Instagram needs an image. Add one, or turn Instagram off", d.problem(ImageChoice.NONE, Picture.None))
        assertEquals("Making your image", d.problem(ImageChoice.AI, Picture.Working))
        assertEquals("Make the image, or choose None", d.problem(ImageChoice.AI, Picture.Failed("No")))
        assertEquals("Add your image, or choose None", d.problem(ImageChoice.OWN, Picture.None))
        assertNull(d.problem(ImageChoice.AI, picture))
        assertNull("only Instagram needs an image", d.copy(networks = setOf(Network.FACEBOOK)).problem(ImageChoice.NONE, Picture.None))
        assertEquals("Pick a time in the future", d.copy(timing = Timing.SCHEDULE, at = Instant.now().minusSeconds(1)).problem(ImageChoice.AI, picture))
    }

    @Test fun socialFields() {
        val d = SocialDraft(setOf(Network.INSTAGRAM, Network.FACEBOOK), mapOf(Network.FACEBOOK to "\nFace one\nTwo ", Network.INSTAGRAM to "Gram", Network.LINKEDIN to "Off"))
        val f = d.fields("p", media)
        assertEquals("photos", f["type"])
        assertEquals("Face one", f["title"])
        assertEquals("Face one\nTwo", f["description"])
        assertEquals("""["facebook","instagram"]""", f["platforms"])
        assertEquals("""{"facebook_title":"","facebook_description":"Face one\nTwo","instagram_title":"","instagram_description":"Gram"}""", f["overrides"])
        assertEquals("text", d.fields("p", null)["type"])
        assertEquals("[]", d.fields("p", null)["stagedMedia"])
    }

    @Test fun photosAreCroppedToWhatInstagramTakes() {
        assertEquals(PhotoFit(0, 0, 1000, 1000, 1000, 1000, false), PhotoFit.of(1000, 1000))
        assertEquals(PhotoFit(0, 250, 1200, 1500, 1200, 1500, true), PhotoFit.of(1200, 2000))
        assertEquals(PhotoFit(545, 0, 1910, 1000, 1440, 754, true), PhotoFit.of(3000, 1000))
        assertEquals(PhotoFit(0, 0, 4000, 3000, 1440, 1080, false), PhotoFit.of(4000, 3000))
    }

    @Test fun serverAnswers() {
        assertEquals("a.b-c_d", Api.sessionToken("sp_session=a.b-c_d; Path=/; HttpOnly"))
        assertNull(Api.sessionToken("other=1"))
        assertEquals("Profile limit reached (1 on the Free plan).", Api.forPhone("Profile limit reached (1 on the Free plan). Upgrade to add more."))
        assertEquals("Reconnect it in the Account tab.", Api.forPhone("Reconnect it on the Users page."))
        assertNull(Network.YOUTUBE.connectProblem("connected"))
        assertNotNull(Network.TIKTOK.connectProblem(null))
        assertNull("the app asks for the Page next", Network.FACEBOOK.connectProblem("select-page"))
        assertNotNull(Network.FACEBOOK.connectProblem("no-pages"))
        assertEquals(2, Json.decodeFromString<Channel>("""{"id":"c","platform":"facebook","handle":"F","status":"pending_page","pages":[{"id":"1","name":"A"},{"id":"2","name":"B"}]}""").pages.size)
        val p = Json.decodeFromString<Post>("""{"request_id":"r","status":"partial","title":"T","scheduled_date":null,"created_at":"x","results":{"instagram":{"status":"failed","error":"No"},"youtube":{"status":"published","url":"https://y"}}}""")
        assertEquals("Posted to 1 of 2 channels", p.heading)
        assertEquals(listOf("youtube", "instagram"), p.orderedResults.map { it.first })
    }
}
