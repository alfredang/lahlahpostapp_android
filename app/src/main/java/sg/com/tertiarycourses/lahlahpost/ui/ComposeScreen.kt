package sg.com.tertiarycourses.lahlahpost.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.VideoCall
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import sg.com.tertiarycourses.lahlahpost.AppModel
import sg.com.tertiarycourses.lahlahpost.Channel
import sg.com.tertiarycourses.lahlahpost.Mode
import sg.com.tertiarycourses.lahlahpost.Network
import sg.com.tertiarycourses.lahlahpost.TikTokOptions
import sg.com.tertiarycourses.lahlahpost.Timing
import sg.com.tertiarycourses.lahlahpost.Upload
import sg.com.tertiarycourses.lahlahpost.privacyLabel

@Composable
fun ComposeScreen(model: AppModel, pad: PaddingValues) {
    model.sent?.let { sent ->
        PostStatus(model, sent, pad, onChange = { model.sent = it }, onGone = model::startAnother, onAnother = model::startAnother, another = if (model.mode == Mode.VIDEO) "Post another video" else "Write another post")
        return
    }
    var writing by remember { mutableStateOf(false) }
    val draft = model.draft
    val social = model.mode == Mode.SOCIAL
    Column(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).testTag("form"), Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 640.dp).padding(16.dp), Arrangement.spacedBy(14.dp)) {
                // A post on its way out belongs to one kind, so it can't be changed until it's gone.
                Segments(Mode.entries, model.mode, { it.label }, { model.mode = it }, enabled = !model.sending)
                Text(if (social) "Write a social post" else "Post a video", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                if (social) SocialForm(model) else {
                    VideoSection(model)
                    ChannelSection(model, Mode.VIDEO, draft.networks) { n, on -> model.draft = model.draft.run { copy(networks = if (on) networks + n else networks - n) } }
                    if (draft.chosen.isNotEmpty()) WordsSection(model) { writing = true }
                    if (Network.TIKTOK in draft.networks) TikTokSection(model)
                    TimingSection(draft.timing, draft.at, { model.draft = model.draft.copy(timing = it) }, { model.draft = model.draft.copy(at = it) })
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                val up = model.upload
                val problem = if (social) model.social.problem else model.problem
                val timing = if (social) model.social.draft.timing else draft.timing
                val count = if (social) model.social.draft.chosen.size else draft.chosen.size
                problem?.let { Quiet(it, Modifier.testTag("problem")) }
                    ?: if (!social && model.sending && up is Upload.Running) Quiet("Uploading ${(up.progress * 100).roundToInt()}%. Keep the app open.") else Unit
                BigButton(
                    when (timing) {
                        Timing.DRAFT -> "Save draft"
                        Timing.SCHEDULE -> "Schedule"
                        Timing.NOW -> if (count > 1) "Post to $count channels" else "Post"
                    },
                    if (social) model.social::send else model::send, Modifier.widthIn(max = 608.dp).testTag("send"), problem == null, model.sending,
                )
            }
        }
    }
    if (writing) WriteSheet(model) { writing = false }
}

@Composable
private fun VideoSection(model: AppModel) {
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(model::take) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::take) }
    val video = model.video
    val upload = model.upload
    if (upload is Upload.Running) {
        val view = LocalView.current
        DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    }
    Section {
        if (video == null) {
            Column(
                Modifier.fillMaxWidth().heightIn(min = 160.dp).clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !model.readingVideo, role = Role.Button) { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }.testTag("pick"),
                Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                if (model.readingVideo) CircularProgressIndicator() else Icon(Icons.Outlined.VideoCall, null, Modifier.size(48.dp), MaterialTheme.colorScheme.primary)
                Text(if (model.readingVideo) "Getting your video" else "Choose a video", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Quiet("Up to 1 GB. Vertical suits all three channels.")
            }
            TextButton({ files.launch(arrayOf("video/*")) }, Modifier.align(Alignment.CenterHorizontally)) { Text("Choose from Files") }
            if (upload is Upload.Failed) Problem(upload.message)
        } else Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(96.dp, 150.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black), Alignment.Center) {
                video.thumbnail?.let { Image(it.asImageBitmap(), null) }
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                Text(video.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                video.seconds?.let { val s = it.roundToInt(); Quiet("%d:%02d".format(s / 60, s % 60)) }
                when (upload) {
                    is Upload.Running -> {
                        Text("Uploading ${(upload.progress * 100).roundToInt()}%", style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator({ upload.progress }, Modifier.fillMaxWidth())
                    }
                    Upload.Done -> Text("Uploaded", color = good, fontWeight = FontWeight.Medium)
                    is Upload.Failed -> { Problem(upload.message); OutlinedButton(model::startUpload) { Text("Try again") } }
                    Upload.None -> Unit
                }
                TextButton(model::removeVideo) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

/** One choice out of a few, side by side. */
@Composable
fun <T> Segments(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, enabled: Boolean = true) =
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, o ->
            SegmentedButton(o == selected, { onSelect(o) }, SegmentedButtonDefaults.itemShape(i, options.size), enabled = enabled, icon = {}) { Text(label(o), textAlign = TextAlign.Center) }
        }
    }

@Composable
fun ChannelSection(model: AppModel, mode: Mode, chosen: Set<Network>, onToggle: (Network, Boolean) -> Unit) = Section("Where should it go?") {
    val profiles = model.info?.profiles.orEmpty()
    if (profiles.size > 1) Choice("Profile", profiles.map { it.id to it.name }, model.profile?.id) { id -> model.choose(profiles.first { it.id == id }) }
    (mode.networks + mode.extras.filter { model.profile?.channel(it)?.isConnected == true }).forEach { n ->
        val channel = model.profile?.channel(n)
        if (channel?.isConnected == true) {
            val on = n in chosen
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("toggle-${n.id}")
                    .toggleable(on, role = Role.Switch) { onToggle(n, it) },
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) { ChannelLabel(n, channel.handle, Modifier.weight(1f)); Switch(on, null) }
        } else Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            ChannelLabel(n, channel.state, Modifier.weight(1f))
            ConnectButton(model, n, channel)
        }
    }
}

@Composable
fun ChannelLabel(n: Network, detail: String, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    NetworkIcon(n.id, 28.dp)
    Column { Text(n.label, fontWeight = FontWeight.SemiBold); Quiet(detail) }
}

/** In words, whether a channel is ready. */
val Channel?.state get() = when {
    this == null -> "Not connected"
    isConnected -> handle
    needsPage -> "No Page chosen"
    else -> "Needs you to sign in again"
}

@Composable
fun ConnectButton(model: AppModel, n: Network, channel: Channel?) {
    val context = LocalContext.current
    FilledTonalButton({ if (channel?.needsPage == true) model.choosingPage = channel else model.connect(n, context::openPage) }, Modifier.testTag("connect-${n.id}"), enabled = model.connecting == null) {
        Text(when { channel == null -> "Connect"; channel.needsPage -> "Choose a Page"; else -> "Reconnect" })
    }
}

@Composable
private fun WordsSection(model: AppModel, onWrite: () -> Unit) = Section("What should it say?") {
    val draft = model.draft
    // AI writes for the video networks; other channels start from what it wrote for those.
    if (draft.chosen.any { it in Mode.VIDEO.networks }) FilledTonalButton(onWrite, Modifier.fillMaxWidth().testTag("write")) {
        Icon(Icons.Outlined.AutoFixHigh, null, Modifier.padding(end = 8.dp).size(20.dp))
        Text("Write it for me")
    }
    model.copyNote?.let { Quiet(it) }
    if (Network.YOUTUBE in draft.networks) {
        Words("YouTube title", draft.title, 100, 1, "title") { model.draft = model.draft.copy(title = it) }
        val ideas = model.titleIdeas.filter { it != draft.title }
        if (ideas.isNotEmpty()) Column {
            Quiet("Or use")
            ideas.forEach { t -> TextButton({ model.draft = model.draft.copy(title = t) }) { Text(t) } }
        }
        Choice("Who can watch on YouTube", listOf("public", "unlisted", "private").map { it to privacyLabel(it) }, draft.youtubePrivacy) { model.draft = model.draft.copy(youtubePrivacy = it) }
    }
    if (draft.isSplit) {
        draft.chosen.forEach { n ->
            Words(n.captionLabel, draft.ownCaptions[n] ?: draft.caption, n.captionLimit, 3, "caption-${n.id}") { model.draft = model.draft.run { copy(ownCaptions = ownCaptions + (n to it)) } }
        }
        TextButton(model::shareCaption) { Text("Use one caption for every channel") }
    } else {
        Words("Caption and hashtags", draft.caption, draft.chosen.minOf { it.captionLimit }, 3, "caption") { model.draft = model.draft.copy(caption = it) }
        if (draft.chosen.size > 1) TextButton(model::splitCaptions) { Text("Write a different caption for each") }
    }
}

@Composable
fun Words(label: String, value: String, limit: Int, lines: Int, tag: String, onChange: (String) -> Unit) =
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth().testTag(tag), label = { Text(label) }, minLines = lines, maxLines = 10,
        isError = value.length > limit, supportingText = { Text("${value.length} of %,d".format(limit)) })

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Choice(label: String, options: List<Pair<String, String>>, selected: String?, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it }) {
        OutlinedTextField(options.firstOrNull { it.first == selected }?.second ?: "Choose", {}, Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable).testTag(label),
            readOnly = true, singleLine = true, label = { Text(label) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) })
        ExposedDropdownMenu(open, { open = false }) {
            options.forEach { (id, text) -> DropdownMenuItem({ Text(text) }, { open = false; onSelect(id) }) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WriteSheet(model: AppModel, close: () -> Unit) {
    var topic by remember { mutableStateOf(listOf(model.draft.title, model.draft.caption).filter { it.isNotBlank() }.joinToString("\n")) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    ModalBottomSheet({ close() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp), Arrangement.spacedBy(14.dp)) {
            Text("What is the video about?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            OutlinedTextField(topic, { topic = it }, Modifier.fillMaxWidth().testTag("topic"), minLines = 4, maxLines = 8,
                placeholder = { Text("A 40-second tip on keeping sourdough starter alive while you travel") })
            Quiet("You get a title, captions, hashtags and emoji for each channel. This text is sent to an AI service, Anthropic's Claude. Your video isn't.")
            error?.let { Problem(it) }
            BigButton(if (model.draft.isSplit) "Write and replace" else "Write", {
                busy = true
                scope.launch {
                    error = model.attempt { model.write(topic.trim()) }
                    busy = false
                    if (error == null) close()
                }
            }, Modifier.testTag("write-now"), topic.isNotBlank(), busy)
        }
    }
}

/** TikTok's rules for apps that post: show the account, ask who can watch with nothing chosen,
 *  leave interactions off, ask about promotion, name the terms. */
@Composable
private fun TikTokSection(model: AppModel) = Section("TikTok settings") {
    LaunchedEffect(model.profile?.id) { if (model.creator == null) model.loadCreator() }
    val t = model.draft.tiktok
    fun set(new: TikTokOptions) { model.draft = model.draft.copy(tiktok = new) }
    val c = model.creator
    val failed = model.creatorError
    if (c == null) {
        if (failed != null) { Problem(failed); OutlinedButton(model::loadCreator) { Text("Try again") } }
        else Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Text("Getting your TikTok account details") }
        return@Section
    }
    Text("Posting as ${c.nickname}${c.username?.let { " (@$it)" }.orEmpty()}")
    Choice("Who can watch on TikTok", c.privacyOptions.filter { !(t.brandedContent && it == "SELF_ONLY") }.map { it to privacyLabel(it) }, t.privacy) { set(model.draft.tiktok.copy(privacy = it)) }
    if (t.brandedContent && "SELF_ONLY" in c.privacyOptions) Quiet("Branded content can't be set to Only me.")
    Option("Allow comments", null, t.allowComment, !c.commentDisabled) { set(t.copy(allowComment = it)) }
    Option("Allow Duet", null, t.allowDuet, !c.duetDisabled) { set(t.copy(allowDuet = it)) }
    Option("Allow Stitch", null, t.allowStitch, !c.stitchDisabled) { set(t.copy(allowStitch = it)) }
    Option("Promotes a brand, product or service", null, t.discloses) { set(t.copy(discloses = it)) }
    if (t.discloses) {
        Option("Your brand", "You are promoting yourself or your own business.", t.ownBrand) { set(t.copy(ownBrand = it)) }
        Option("Branded content", "You are promoting another brand or a third party.", t.brandedContent) { set(t.withBranded(it)) }
        if (t.ownBrand || t.brandedContent) Quiet("TikTok will label your video “${if (t.brandedContent) "Paid partnership" else "Promotional content"}”.")
    }
    val link = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary))
    Text(buildAnnotatedString {
        append("By posting, you agree to TikTok's ")
        if (t.brandedContent) {
            withLink(LinkAnnotation.Url("https://www.tiktok.com/legal/page/global/bc-policy/en", link)) { append("Branded Content Policy") }
            append(" and ")
        }
        withLink(LinkAnnotation.Url("https://www.tiktok.com/legal/page/global/music-usage-confirmation/en", link)) { append("Music Usage Confirmation") }
        append(". It can take a few minutes for the video to appear on your profile.")
    }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Option(title: String, detail: String?, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, enabled, Role.Switch, onChange), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
            detail?.let { Quiet(it) }
        }
        Switch(on, null, enabled = enabled)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimingSection(timing: Timing, chosen: Instant, onTiming: (Timing) -> Unit, onTime: (Instant) -> Unit) = Section("When?") {
    Segments(Timing.entries, timing, { it.label }, onTiming)
    if (timing == Timing.DRAFT) Quiet("Saved in History. Nothing is posted until you say so.")
    if (timing != Timing.SCHEDULE) return@Section

    val zone = ZoneId.systemDefault()
    val at = chosen.atZone(zone)
    var picking by remember { mutableStateOf<String?>(null) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ picking = "date" }) { Text(at.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))) }
        OutlinedButton({ picking = "time" }) { Text(at.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))) }
    }
    when (picking) {
        "date" -> {
            val s = rememberDatePickerState(at.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            DatePickerDialog({ picking = null }, confirmButton = {
                TextButton({
                    s.selectedDateMillis?.let { ms -> onTime(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().atTime(at.toLocalTime()).atZone(zone).toInstant()) }
                    picking = null
                }) { Text("OK") }
            }, dismissButton = { TextButton({ picking = null }) { Text("Cancel") } }) { DatePicker(s) }
        }
        "time" -> {
            val s = rememberTimePickerState(at.hour, at.minute)
            DatePickerDialog({ picking = null }, confirmButton = {
                TextButton({ onTime(at.with(LocalTime.of(s.hour, s.minute)).toInstant()); picking = null }) { Text("OK") }
            }, dismissButton = { TextButton({ picking = null }) { Text("Cancel") } }) { TimePicker(s, Modifier.align(Alignment.CenterHorizontally).padding(24.dp)) }
        }
    }
}
