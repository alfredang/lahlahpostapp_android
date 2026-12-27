package sg.com.tertiarycourses.lahlahpost

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The app against a real LahLah Post server. Skipped unless given -e server, -e email and -e password.
 *  The account needs YouTube and Instagram connected. Saves a draft and deletes it; posts nothing. */
@RunWith(AndroidJUnit4::class)
class LiveServerTest {
    @get:Rule val compose = createEmptyComposeRule()
    private fun await(m: SemanticsMatcher) = try {
        compose.waitUntil(60_000) { compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty() }
    } catch (e: ComposeTimeoutException) {
        val shown = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].joinToString() }
        throw AssertionError("Waited for ${m.description}; on screen: $shown", e)
    }
    private fun tag(t: String) = compose.onNodeWithTag(t)
    private fun text(t: String) = compose.onNodeWithText(t)

    @Test fun draftRoundTrip() {
        val args = InstrumentationRegistry.getArguments()
        val server = args.getString("server")
        assumeTrue("no server given", server != null)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val clip = File(context.cacheDir, "starter-tips.mp4")
        instrumentation.context.assets.open("starter-tips.mp4").use { i -> clip.outputStream().use(i::copyTo) }
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java).putExtra("server", server).putExtra("reset", true).putExtra("video", Uri.fromFile(clip).toString())).use {
            await(hasTestTag("email"))
            text("Use a password instead").performScrollTo().performClick()
            tag("email").performTextInput(args.getString("email")!!)
            tag("password").performTextInput("wrong-password")
            tag("submit").performScrollTo().performClick()
            await(hasText("Invalid", substring = true, ignoreCase = true))
            tag("password").performTextReplacement(args.getString("password")!!)
            tag("submit").performScrollTo().performClick()
            await(hasTestTag("send"))
            await(hasText("Uploaded"))

            val title = "Draft from Android ${System.currentTimeMillis() / 1000}"
            tag("title").performScrollTo().performTextInput(title)
            tag("caption").performScrollTo().performTextInput("One caption for both #test")
            text("Draft").performScrollTo().performClick()
            text("Save draft").performClick()
            await(hasText("Draft saved"))
            text("History").performClick()
            await(hasText(title))
            text(title).performClick()
            await(hasText("Post now"))
            text("Delete").performScrollTo().performClick()
            text("Delete post").performClick()
            compose.waitUntil(60_000) { compose.onAllNodes(hasText(title)).fetchSemanticsNodes().isEmpty() }
            await(hasText("History"))
        }
    }
}
