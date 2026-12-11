package dev.sakura.mobile

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import java.io.File
import java.io.IOException

@Composable
internal fun UpdateMenu(context: Context) {
    val client = remember(context) { UpdateClient(context) }
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Long?>(null) }
    var release by remember { mutableStateOf<UpdateRelease?>(null) }
    var draft by remember { mutableStateOf("") }
    var apk by remember { mutableStateOf<File?>(null) }
    var notice by remember {
        mutableStateOf("")
    }
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    suspend fun downloadVerified(available: UpdateRelease, installAutomatically: Boolean) {
        progress = 0
        notice = "Downloading verified update…"
        try {
            apk = client.download(available) { progress = it }
            notice = "APK verified. Ready to install."
            if (installAutomatically) {
                val verified = apk
                if (verified != null && context.packageManager.canRequestPackageInstalls()) {
                    runCatching { context.startActivity(client.installer(verified)) }
                        .onFailure { notice = "Verified update ready. Tap Install update." }
                } else notice = "Verified update ready. Tap Install update to allow Android installation."
            }
        } finally {
            progress = null
        }
    }

    suspend fun check(showAvailable: Boolean) {
        if (busy) return
        busy = true
        notice = "Checking GitHub…"
        try {
            val result = client.check()
            if (release != result) apk = null
            release = result
            notice = if (result == null) "Sakura Mobile is up to date." else "Update available"
            if (result != null && showAvailable && apk?.isFile != true) {
                open = true
                downloadVerified(result, installAutomatically = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            notice = "GitHub is unreachable. You can still use Sakura on your local network."
        } catch (e: Exception) {
            notice = e.message ?: "Could not check for updates."
        } finally {
            busy = false
        }
    }

    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                check(showAvailable = true)
                delay(30 * 60 * 1000L)
            }
        }
    }

    OutlinedButton(onClick = { open = true }) { Text("Settings") }

    if (open) AlertDialog(
        onDismissRequest = { open = false; draft = "" },
        title = { Text("Settings") },
        confirmButton = { TextButton(onClick = { open = false; draft = "" }) { Text("Close") } },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("App updates", style = MaterialTheme.typography.titleMedium)
                Text("Installed version ${client.versionName}")
                Text(notice)
                Text("Updates are checked from the public Sakura Mobile GitHub releases. No token is required.")
                OutlinedButton(enabled = !busy, onClick = {
                    scope.launch { check(showAvailable = false) }
                }) { Text("Check for Updates") }

                val available = release
                if (available != null) {
                    HorizontalDivider()
                    Text(available.title, style = MaterialTheme.typography.titleMedium)
                    if (available.notes.isNotBlank()) Text(available.notes)
                    val received = progress
                    if (received != null) {
                        val fraction = (received.toDouble() / available.size).toFloat()
                        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                        Text("${(fraction * 100).toInt()}% downloaded")
                    }
                    val downloaded = apk?.takeIf { it.isFile }
                    if (downloaded != null) Button(enabled = !busy, onClick = {
                        val allowed = context.packageManager.canRequestPackageInstalls()
                        runCatching { context.startActivity(client.installer(downloaded)) }
                            .onSuccess {
                                if (!allowed) notice = "Allow installs from Sakura Mobile, then return and tap Install update."
                            }
                            .onFailure { notice = "Could not open the Android installer." }
                    }) { Text("Install update") }
                    else Button(enabled = !busy, onClick = {
                        busy = true
                        progress = 0
                        notice = "Downloading APK…"
                        scope.launch {
                            try {
                                downloadVerified(available, installAutomatically = false)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: IOException) {
                                notice = "The APK download failed. Check your connection and try again."
                            } catch (e: Exception) {
                                notice = e.message ?: "The update could not be verified."
                            } finally {
                                busy = false
                                progress = null
                            }
                        }
                    }) { Text("Download APK") }
                }
            }
        },
    )
}
