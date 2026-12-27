package sg.com.tertiarycourses.lahlahpost.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import sg.com.tertiarycourses.lahlahpost.AppModel

const val PRIVACY = "https://www.tertiaryinfotech.com/privacy"
const val TERMS = "https://www.tertiaryinfotech.com/terms"

private enum class Step { EMAIL, CODE, PASSWORD }

@Composable
fun SignInScreen(model: AppModel) {
    var step by rememberSaveable { mutableStateOf(Step.EMAIL) }
    var email by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val ready = when (step) {
        Step.EMAIL -> '@' in email
        Step.CODE -> code.length == 6
        Step.PASSWORD -> '@' in email && password.isNotEmpty()
    }
    fun submit() {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            error = model.attempt {
                when (step) {
                    Step.EMAIL -> { model.api.requestCode(email.trim()); step = Step.CODE }
                    Step.CODE -> { model.api.verify(email.trim(), code); model.signedIn() }
                    Step.PASSWORD -> { model.api.logIn(email.trim(), password); model.signedIn() }
                }
            }
            busy = false
        }
    }
    BackHandler(step != Step.EMAIL) { step = Step.EMAIL; error = null; code = "" }

    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).padding(24.dp).padding(top = 24.dp), Arrangement.spacedBy(16.dp)) {
            LogoMark(64.dp)
            Text("Post everywhere at once", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text("Videos for YouTube, TikTok and Instagram. Posts for Facebook, LinkedIn and Instagram that AI can write for you.", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            model.signInNotice?.let { Text(it) }
            if (step == Step.CODE) {
                Text("We sent a 6-digit code to ${email.trim()}.")
                OutlinedTextField(code, { new -> code = new.filter(Char::isDigit).take(6); if (code.length == 6) submit() }, Modifier.fillMaxWidth().testTag("code"),
                    label = { Text("6-digit code") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done))
            } else {
                OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth().testTag("email"), label = { Text("Email") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = if (step == Step.EMAIL) ImeAction.Done else ImeAction.Next),
                    keyboardActions = KeyboardActions(onDone = { if (ready) submit() }))
                if (step == Step.PASSWORD) OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth().testTag("password"), label = { Text("Password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (ready) submit() }))
            }
            error?.let { Problem(it) }
            BigButton(if (step == Step.EMAIL) "Email me a code" else "Sign in", ::submit, Modifier.testTag("submit"), ready, busy)
            TextButton({ step = if (step == Step.EMAIL) Step.PASSWORD else Step.EMAIL; error = null; code = "" }, enabled = !busy) {
                Text(when (step) { Step.EMAIL -> "Use a password instead"; Step.CODE -> "Use another email"; Step.PASSWORD -> "Email me a code instead" })
            }
            val link = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium))
            Text(buildAnnotatedString {
                append("New here? Signing in with a code makes your account. By continuing you agree to the ")
                withLink(LinkAnnotation.Url(TERMS, link)) { append("Terms") }
                append(" and ")
                withLink(LinkAnnotation.Url(PRIVACY, link)) { append("Privacy Policy") }
                append(".")
            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
