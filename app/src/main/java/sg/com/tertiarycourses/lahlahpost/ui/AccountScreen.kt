package sg.com.tertiarycourses.lahlahpost.ui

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import sg.com.tertiarycourses.lahlahpost.AppModel
import sg.com.tertiarycourses.lahlahpost.BuildConfig
import sg.com.tertiarycourses.lahlahpost.Channel
import sg.com.tertiarycourses.lahlahpost.Network
import sg.com.tertiarycourses.lahlahpost.ThemeChoice

@Composable
fun AccountScreen(model: AppModel, pad: PaddingValues) {
    var removing by remember { mutableStateOf<Channel?>(null) }
    var signingOut by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Box(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).testTag("account"), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).padding(16.dp), Arrangement.spacedBy(14.dp)) {
            Text("Account", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Section("Channels") {
                Network.entries.forEach { n ->
                    val channel = model.profile?.channel(n)
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        ChannelLabel(n, channel.state, Modifier.weight(1f))
                        if (channel?.isConnected == true) TextButton({ removing = channel }, Modifier.testTag("disconnect-${n.id}")) { Text("Disconnect") }
                        else ConnectButton(model, n, channel)
                    }
                }
            }
            Section("Theme") {
                var theme by remember { mutableStateOf(ThemeChoice.saved(context)) }
                Segments(ThemeChoice.entries, theme, { it.label }, { theme = it; context.findActivity()?.let(it::use) })
                if (theme == ThemeChoice.SYSTEM) Quiet("Follows your phone's setting.")
            }
            Section("About") {
                Column {
                    listOf(
                        "Privacy Policy" to PRIVACY, "Terms" to TERMS,
                        "YouTube Terms of Service" to "https://www.youtube.com/t/terms", "Google Privacy Policy" to "https://policies.google.com/privacy",
                        "Email support" to "mailto:enquiry@tertiaryinfotech.com?subject=LahLah%20Post%20app",
                    ).forEach { (label, url) ->
                        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { context.openLink(url) }, Alignment.CenterStart) { Text(label, color = MaterialTheme.colorScheme.primary) }
                    }
                    Quiet("Version ${BuildConfig.VERSION_NAME}", Modifier.padding(top = 8.dp))
                }
            }
            Section("Signed in as") {
                Text(model.info?.email.orEmpty())
                OutlinedButton({ signingOut = true }, Modifier.fillMaxWidth()) { Text("Sign out") }
                TextButton({ deleting = true }, Modifier.fillMaxWidth().testTag("delete-account")) { Text("Delete account", color = MaterialTheme.colorScheme.error) }
                Quiet("Deleting removes your LahLah Post account, connected channels and post history. Posts already on your channels stay there.")
            }
        }
    }
    removing?.let { c ->
        Confirm("Disconnect ${Network.nameOf(c.platform)}?", "Scheduled posts to it will fail.", "Disconnect channel", { removing = null }) { model.run { model.api.disconnect(c.id); model.refresh() } }
    }
    if (signingOut) Confirm("Sign out of LahLah Post?", "Scheduled posts still go out.", "Sign out now", { signingOut = false }, model::signOut)
    if (deleting) Confirm("Delete your account?", "Your account, channels, scheduled posts and history are deleted now. This can't be undone.", "Delete my account", { deleting = false }) {
        model.run { model.api.deleteAccount(); model.signOut() }
    }
}
