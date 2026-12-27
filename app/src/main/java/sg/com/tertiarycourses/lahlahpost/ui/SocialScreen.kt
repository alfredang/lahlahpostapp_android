package sg.com.tertiarycourses.lahlahpost.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import sg.com.tertiarycourses.lahlahpost.AppModel
import sg.com.tertiarycourses.lahlahpost.Channel
import sg.com.tertiarycourses.lahlahpost.ImageChoice
import sg.com.tertiarycourses.lahlahpost.Mode
import sg.com.tertiarycourses.lahlahpost.Network
import sg.com.tertiarycourses.lahlahpost.Picture
import sg.com.tertiarycourses.lahlahpost.SocialComposer

/** A post in words, with or without an image: say what it's about, and AI writes one for each channel. */
@Composable
fun SocialForm(model: AppModel) {
    val s = model.social
    Section("What's the post about?") {
        OutlinedTextField(s.brief, { s.brief = it }, Modifier.fillMaxWidth().testTag("brief"), minLines = 4, maxLines = 10,
            placeholder = { Text("Our new weekend pottery class for beginners starts on 6 February. Eight places, clay and firing included.") })
        Quiet("Put in the facts you want mentioned: dates, prices, links. AI won't add its own.")
    }
    ChannelSection(model, Mode.SOCIAL, s.draft.networks) { n, on -> s.draft = s.draft.run { copy(networks = if (on) networks + n else networks - n) } }
    ImageSection(s)
    PostsSection(s)
    TimingSection(s.draft.timing, s.draft.at, { s.draft = s.draft.copy(timing = it) }, { s.draft = s.draft.copy(at = it) })
}

@Composable
private fun ImageSection(s: SocialComposer) = Section("Image") {
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(s::take) }
    val picture = s.picture
    Segments(ImageChoice.entries, s.image, { it.label }, s::choose)
    val done = picture as? Picture.Done
    done?.preview?.let {
        Image(it.asImageBitmap(), "The image that goes with your post",
            Modifier.align(Alignment.CenterHorizontally).widthIn(max = 320.dp).fillMaxWidth().aspectRatio(it.width.toFloat() / it.height).clip(RoundedCornerShape(12.dp)).testTag("picture"), contentScale = ContentScale.Fit)
    }
    when (s.image) {
        ImageChoice.NONE -> Unit
        ImageChoice.AI -> if (s.canMakeImages == false) Quiet("AI images aren't available yet. Add your own image, or post without one.") else {
            OutlinedTextField(s.describe, { s.describe = it.take(2000) }, Modifier.fillMaxWidth().testTag("describe"), minLines = 2, maxLines = 6,
                label = { Text("What should it show?") }, placeholder = { Text("Leave empty and AI picks something that fits your post") })
            if (picture is Picture.Working) Busy("Making your image. This can take a minute.")
            else FilledTonalButton(s::makeImage, Modifier.testTag("make-image"), enabled = s.describe.isNotBlank()) { Text(if (done != null) "Make another" else "Make the image") }
            Quiet(if (done != null) "Check it before you post." else "The description is sent to an AI service, OpenAI.")
        }
        ImageChoice.OWN -> {
            if (picture is Picture.Working) Busy("Uploading your image")
            else FilledTonalButton({ gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.testTag("pick-image")) { Text(if (done != null) "Choose another image" else "Choose an image") }
            if (done?.cropped == true) Quiet("Cropped to a shape Instagram accepts. This is what gets posted.")
        }
    }
    if (picture is Picture.Failed) Problem(picture.message)
}

@Composable
private fun Busy(text: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    Text(text)
}

@Composable
private fun PostsSection(s: SocialComposer) = Section("Your posts") {
    if (s.writing) Busy("Writing your posts") else FilledTonalButton(s::write, Modifier.fillMaxWidth().testTag("write-posts"), enabled = s.brief.isNotBlank()) {
        Icon(Icons.Outlined.AutoFixHigh, null, Modifier.padding(end = 8.dp).size(20.dp))
        Text(if (s.editing) "Write again and replace" else "Write my posts")
    }
    s.writeError?.let { Problem(it) }
    s.note?.let { Quiet(it) }
    if (!s.editing) {
        Quiet("What you typed is sent to an AI service, Anthropic's Claude.")
        TextButton({ s.editing = true }, Modifier.testTag("write-myself")) { Text("I'll write them myself") }
    } else s.draft.chosen.forEach { n ->
        Words(if (n == Network.INSTAGRAM) n.captionLabel else "${n.label} post", s.draft.posts[n].orEmpty(), n.captionLimit, 4, "post-${n.id}") { s.draft = s.draft.run { copy(posts = posts + (n to it)) } }
    }
}

/** Facebook posts go to a Page, so a new connection needs one chosen. */
@Composable
fun PageDialog(model: AppModel, channel: Channel) {
    var id by remember(channel.id) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun act(work: suspend () -> Unit) { busy = true; model.run({ busy = false }, work) }
    fun use(page: String) = act { model.choosePage(channel, page) }
    val close = { model.choosingPage = null }
    AlertDialog(close, title = { Text("Which Facebook Page?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (channel.pages.isNotEmpty()) {
                    Text("Your posts go to the Page you choose.")
                    channel.pages.forEach { p -> TextButton({ use(p.id) }, Modifier.fillMaxWidth().testTag("page-${p.id}"), enabled = !busy) { Text(p.name) } }
                } else {
                    Text("Facebook didn't list your Pages, so enter the Page's ID. On your Page, open the ⋯ menu, then About this profile, then Page transparency.")
                    OutlinedTextField(id, { id = it }, Modifier.fillMaxWidth().testTag("page-id"), singleLine = true, label = { Text("Page ID") })
                }
                TextButton({ act { model.api.disconnect(channel.id); model.refresh(); model.choosingPage = null } }, Modifier.fillMaxWidth(), enabled = !busy) { Text("Use a different Facebook login") }
            }
        },
        confirmButton = { if (channel.pages.isEmpty()) TextButton({ use(id.trim()) }, enabled = id.isNotBlank() && !busy) { Text("Use this Page") } },
        dismissButton = { TextButton(close) { Text("Later") } })
}
