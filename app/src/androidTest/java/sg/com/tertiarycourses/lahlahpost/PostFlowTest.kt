package sg.com.tertiarycourses.lahlahpost

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.SemanticsMatcher
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PostFlowTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun await(m: SemanticsMatcher) = compose.waitUntil(30_000) { compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty() }
    private fun awaitText(t: String) = await(hasText(t))
    private fun tag(t: String) = compose.onNodeWithTag(t)
    private fun text(t: String) = compose.onNodeWithText(t)

    private fun open(video: File? = null, block: () -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(context, MainActivity::class.java).putExtra("demo", true).putExtra("reset", true).putExtra("video", video?.let { Uri.fromFile(it).toString() })
        ActivityScenario.launch<MainActivity>(intent).use { await(hasTestTag("email")); block() }
    }

    private fun signIn(block: () -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val clip = File(context.cacheDir, "starter-tips.mp4")
        InstrumentationRegistry.getInstrumentation().context.assets.open("starter-tips.mp4").use { i -> clip.outputStream().use(i::copyTo) }
        open(clip) {
            text("Use a password instead").performScrollTo().performClick()
            tag("email").performTextInput("sunny@example.com")
            tag("password").performTextInput("secret-pass")
            tag("submit").performScrollTo().performClick()
            await(hasTestTag("send"))
            block()
        }
    }

    @Test fun signInHeroAndKeyboard() = open {
        text("A video").assertIsSelected()
        text("A social post").performClick().assertIsSelected()
        text("Let AI write a post for Facebook, LinkedIn and Instagram.").assertExists()
        tag("submit").assertIsNotEnabled()
        tag("email").performScrollTo().performClick()
        tag("email").performTextInput("sunny@example.com")
        // The button stays above the keyboard, and typing isn't lost when the page moves.
        tag("submit").assertIsDisplayed().assertIsEnabled().performClick()
        await(hasTestTag("code"))
        tag("code").assertIsFocused()
        text("We sent a 6-digit code to sunny@example.com.").assertExists()
        tag("code").performTextInput("123456")
        await(hasTestTag("send"))
    }

    @Test fun writeAndPostToThreeChannels() = signIn {
        awaitText("Uploaded")
        tag("send").assertIsNotEnabled()
        tag("write").performScrollTo().performClick()
        tag("topic").performTextInput("Keeping sourdough starter alive on holiday")
        tag("write-now").performScrollTo().performClick()
        await(hasTestTag("caption-tiktok"))
        await(hasTestTag("Who can watch on TikTok"))
        tag("problem").assertTextEquals("Choose who can watch on TikTok")
        tag("Who can watch on TikTok").performScrollTo().performClick()
        text("Everyone").performClick()
        text("Post to 3 channels").assertIsEnabled().performClick()
        awaitText("Posted")
        tag("another").performClick()
        await(hasTestTag("pick"))

        text("History").performClick()
        awaitText("Three knife cuts every cook needs")
        text("Three knife cuts every cook needs").performClick()
        awaitText("Post now instead")
        text("Delete").performScrollTo().performClick()
        text("Delete post").performClick()
        awaitText("How to feed a sourdough starter")
        text("Three knife cuts every cook needs").assertDoesNotExist()
    }

    @Test fun writeSocialPostsWithAnImage() = signIn {
        text("Social marketing").performClick()
        awaitText("What's the post about?")
        tag("problem").assertTextEquals("Write your posts first")
        tag("connect-facebook").performScrollTo().performClick()
        await(hasTestTag("page-g1"))
        tag("page-g1").performClick()
        await(hasTestTag("toggle-facebook"))
        tag("brief").performScrollTo().performTextInput("Beginners' pottery class from 6 February")
        tag("write-posts").performScrollTo().performClick()
        await(hasTestTag("post-linkedin"))
        await(hasTestTag("post-facebook"))
        tag("problem").assertTextEquals("Instagram needs an image. Add one, or turn Instagram off")
        text("AI image").performScrollTo().performClick()
        tag("describe").performScrollTo().performTextInput("A blue bowl")
        tag("make-image").performScrollTo().performClick()
        await(hasTestTag("picture"))
        text("Post to 3 channels").assertIsEnabled().performClick()
        awaitText("Posted")
        text("Facebook").assertExists()
        text("LinkedIn").assertExists()
        text("YouTube").assertDoesNotExist()
        text("Write another post").performClick()
        await(hasTestTag("brief"))
        text("Video marketing").performClick()
        awaitText("Uploaded") // the video made before is still there
    }

    @Test fun themeIsLightUntilChangedAndSurvivesSigningOut() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences("look", Context.MODE_PRIVATE).edit().clear().commit()
        val night = { compose.runOnIdle { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull()?.resources?.configuration?.isNightModeActive } }
        fun awaitNight(on: Boolean) = compose.waitUntil(15_000) { night() == on }
        signIn {
            awaitNight(false)
            text("Account").performClick()
            text("Dark").performScrollTo().performClick()
            awaitNight(true)
            text("Sign out").performScrollTo().performClick()
            text("Sign out now").performClick()
            await(hasTestTag("email"))
            awaitNight(true)
        }
        context.getSharedPreferences("look", Context.MODE_PRIVATE).edit().clear().commit()
        ThemeChoice.LIGHT.tellSystem(context)
    }

    @Test fun accountHasLinksAndDeletion() = signIn {
        text("Account").performClick()
        await(hasTestTag("disconnect-youtube"))
        tag("disconnect-youtube").performClick()
        text("Disconnect channel").performClick()
        await(hasTestTag("connect-youtube"))
        text("Privacy Policy").assertExists()
        text("Terms").assertExists()
        tag("delete-account").performScrollTo().performClick()
        text("Delete my account").performClick()
        await(hasTestTag("email"))
    }
}
