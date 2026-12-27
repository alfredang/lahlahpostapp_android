package sg.com.tertiarycourses.lahlahpost.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.delay
import sg.com.tertiarycourses.lahlahpost.Api
import sg.com.tertiarycourses.lahlahpost.ApiException
import sg.com.tertiarycourses.lahlahpost.AppModel
import sg.com.tertiarycourses.lahlahpost.Network
import sg.com.tertiarycourses.lahlahpost.Post
import sg.com.tertiarycourses.lahlahpost.PostResult
import sg.com.tertiarycourses.lahlahpost.Tab

private fun String.localTime(style: FormatStyle): String? =
    runCatching { Instant.parse(this).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDateTime(style, FormatStyle.SHORT)) }.getOrNull()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(model: AppModel, pad: PaddingValues) {
    var posts by remember { mutableStateOf<List<Post>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<Post?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) }
    LaunchedEffect(round, open == null) {
        error = model.attempt { posts = model.api.posts() }
        refreshing = false
    }
    open?.let { p ->
        BackHandler { open = null }
        PostStatus(model, p, pad, onChange = { open = it }, onBack = { open = null }, onGone = { open = null })
        return
    }
    val list = posts
    Column(Modifier.fillMaxSize().padding(pad)) {
        Text("History", Modifier.padding(16.dp), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        when {
            list == null && error != null -> Message("Couldn't load your posts", error!!, "Try again") { round++ }
            list == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            list.isEmpty() -> Message("No posts yet", "Posts you send, schedule or save show up here.", "Make a post") { model.tab = Tab.POST }
            else -> PullToRefreshBox(refreshing, { refreshing = true; round++ }, Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    items(list, key = { it.id }) { p -> PostRow(p) { open = p } }
                }
            }
        }
    }
}

@Composable
private fun PostRow(p: Post, onClick: () -> Unit) =
    Surface(Modifier.widthIn(max = 640.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(6.dp)) {
            Text(p.title.ifEmpty { "Untitled" }, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                p.orderedResults.forEach { NetworkIcon(it.first, 16.dp) }
                if (p.status == "failed") Problem(p.heading, Modifier.weight(1f)) else Quiet(p.heading, Modifier.weight(1f))
            }
            (p.scheduledDate ?: p.createdAt).localTime(FormatStyle.MEDIUM)?.let { Quiet(it) }
        }
    }

/** One post: progress while it publishes, then a link or a reason per channel. */
@Composable
fun PostStatus(model: AppModel, post: Post, pad: PaddingValues, onChange: (Post) -> Unit, onGone: () -> Unit, onAnother: (() -> Unit)? = null, another: String = "", onBack: (() -> Unit)? = null) {
    var busy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val change by rememberUpdatedState(onChange)
    LaunchedEffect(post.id, post.status) {
        while (post.status == "publishing") {
            delay(2500)
            // A missed check is fine; the next one catches up.
            try { change(model.api.post(post.id)) } catch (e: ApiException) { continue }
        }
    }
    fun act(work: suspend () -> Unit) { busy = true; model.run({ busy = false }) { work(); change(model.api.post(post.id)) } }

    Box(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(16.dp), Arrangement.spacedBy(14.dp)) {
            onBack?.let { IconButton(it) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            Text(post.heading, Modifier.testTag("heading"), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Quiet(when (post.status) {
                "scheduled" -> post.scheduledDate?.localTime(FormatStyle.FULL)?.let { "It goes out on $it." } ?: "It goes out at the time you chose."
                "draft" -> "Nothing has been posted."
                "publishing" -> "Each network takes a minute or two. You can close the app; posting carries on."
                "published" -> "Open each link to see how it looks."
                else -> "The reason is beside each channel."
            })
            Section { post.orderedResults.forEach { (platform, r) -> ResultRow(platform, r, post.status == "publishing") } }
            onAnother?.let { BigButton(another, it, Modifier.testTag("another")) }
            if (post.status == "draft" || post.status == "scheduled") {
                OutlinedButton({ act { model.api.publishNow(post.id) } }, Modifier.fillMaxWidth(), enabled = !busy) { Text(if (post.status == "draft") "Post now" else "Post now instead") }
                TextButton({ deleting = true }, Modifier.fillMaxWidth(), enabled = !busy) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            } else if (post.status == "failed" || post.status == "partial") {
                OutlinedButton({ act { model.api.retry(post.id) } }, Modifier.fillMaxWidth(), enabled = !busy) { Text("Try the failed channels again") }
            }
        }
    }
    if (deleting) Confirm("Delete this post?", "It won't be published.", "Delete post", { deleting = false }) { model.run { model.api.delete(post.id); onGone() } }
}

@Composable
private fun ResultRow(platform: String, r: PostResult, publishing: Boolean) = Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    val context = LocalContext.current
    NetworkIcon(platform, 26.dp)
    Column(Modifier.weight(1f)) {
        val name = Network.nameOf(platform)
        Text(name, fontWeight = FontWeight.SemiBold)
        if (r.error != null) Problem(Api.forPhone(r.error) ?: r.error)
        else r.url?.let { u -> TextButton({ context.openLink(u) }, contentPadding = PaddingValues(0.dp)) { Text("Open on $name") } }
    }
    when {
        r.status == "published" -> Icon(Icons.Filled.CheckCircle, "Posted", tint = good)
        r.status == "failed" -> Icon(Icons.Filled.Cancel, "Failed", tint = MaterialTheme.colorScheme.error)
        publishing && r.isWorking -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    }
}
