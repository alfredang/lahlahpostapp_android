package sg.com.tertiarycourses.lahlahpost.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import sg.com.tertiarycourses.lahlahpost.AppModel
import sg.com.tertiarycourses.lahlahpost.Phase
import sg.com.tertiarycourses.lahlahpost.Tab

@Composable
fun App(model: AppModel) {
    when (model.phase) {
        Phase.LOADING -> Box(Modifier.fillMaxSize(), Alignment.Center) { LogoMark(72.dp) }
        Phase.SIGNED_OUT -> SignInScreen(model)
        Phase.OFFLINE -> Message("Can't reach LahLah Post", "Check your connection and try again.", "Try again", model::load)
        Phase.SIGNED_IN -> Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(model.tab == t, { model.tab = t }, label = { Text(t.label) }, icon = {
                            Icon(when (t) { Tab.POST -> Icons.Outlined.AddBox; Tab.HISTORY -> Icons.Outlined.History; Tab.ACCOUNT -> Icons.Outlined.AccountCircle }, null)
                        })
                    }
                }
            },
        ) { pad ->
            when (model.tab) {
                Tab.POST -> ComposeScreen(model, pad)
                Tab.HISTORY -> HistoryScreen(model, pad)
                Tab.ACCOUNT -> AccountScreen(model, pad)
            }
        }
    }
    model.choosingPage?.let { PageDialog(model, it) }
    model.error?.let { m ->
        AlertDialog({ model.error = null }, title = { Text("That didn't work") }, text = { Text(m) },
            confirmButton = { TextButton({ model.error = null }) { Text("OK") } })
    }
}

@Composable
fun Message(title: String, detail: String, action: String, onAction: () -> Unit) =
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Quiet(detail)
        BigButton(action, onAction)
    }

@Composable
fun Confirm(question: String, detail: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) =
    AlertDialog(onDismiss, title = { Text(question) }, text = { Text(detail) },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(action, color = MaterialTheme.colorScheme.error) } })

/** Each network's own sign-in page, in the browser, so the app never sees the password. */
fun Context.openPage(uri: Uri) = CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this, uri)

tailrec fun Context.findActivity(): Activity? = this as? Activity ?: (this as? ContextWrapper)?.baseContext?.findActivity()

fun Context.openLink(url: String) {
    try { startActivity(Intent(if (url.startsWith("mailto:")) Intent.ACTION_SENDTO else Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: ActivityNotFoundException) { /* no app for it */ }
}
