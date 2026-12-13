package com.example.productivity.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.net.Uri
import com.example.productivity.data.DataBackup
import com.example.productivity.ui.components.AppSnackbar
import com.example.productivity.ui.components.InfoNote
import com.example.productivity.ui.components.SectionLabel
import com.example.productivity.ui.components.bottomRule
import com.example.productivity.ui.components.dmSans
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvBg1
import com.example.productivity.ui.theme.GruvBg2
import com.example.productivity.ui.theme.GruvFg3
import com.example.productivity.ui.theme.GruvRed
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/**
 * Settings: for now, the user's data. The app is fully local, so backups are files the user
 * exports and keeps where they like.
 */
@Composable
fun SettingsScreen(backup: DataBackup, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val locale = LocalConfiguration.current.locales[0]
    var working by remember { mutableStateOf(false) }
    /** The backup chosen to import, waiting for the user to confirm. */
    var importing by rememberSaveable { mutableStateOf<Uri?>(null) }
    var undoing by rememberSaveable { mutableStateOf(false) }

    fun run(done: String?, action: suspend () -> Unit) {
        working = true
        scope.launch {
            val message = try {
                action()
                done
            } catch (e: Exception) {
                e.message ?: "That didn't work."
            }
            working = false
            message?.let { snackbar.showSnackbar(it) }
        }
    }

    val exportTo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) run("Exported your habits and tasks.") { backup.export(uri) }
    }
    val importFrom = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importing = uri
    }

    Box(modifier.fillMaxSize().background(GruvBg0)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Text(
                "Settings",
                style = dmSans(34, FontWeight.Bold),
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 24.dp),
            )
            Column(Modifier.padding(horizontal = 24.dp)) { SectionLabel("Your data") }
            SettingRow("Export data", "Save your habits and tasks to a file", enabled = !working) {
                exportTo.launch("productivity-backup-${LocalDate.now()}.db")
            }
            SettingRow("Import data", "Replace everything with a backup file", enabled = !working) {
                importFrom.launch(arrayOf("*/*"))
            }
            val saved = backup.beforeImport
            if (saved.exists()) {
                val date = Instant.ofEpochMilli(saved.lastModified()).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("d MMMM, HH:mm", locale))
                SettingRow("Undo last import", "Go back to your data from before importing on $date", enabled = !working) {
                    undoing = true
                }
            }
            InfoNote(
                "Everything stays on this phone; nothing is backed up online. Export now and then, " +
                    "and keep the file somewhere safe, so a lost or reset phone doesn't take your " +
                    "habits and tasks with it.",
                modifier = Modifier.padding(24.dp),
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp)) { AppSnackbar(it) }
    }

    importing?.let { uri ->
        ConfirmDialog(
            title = "Replace everything?",
            text = "All habits and tasks will be replaced with the ones in this backup, and the app " +
                "will restart. Until your next import, Settings can undo it.",
            confirm = "Replace",
            onConfirm = {
                importing = null
                run(done = null) {
                    backup.import(uri)
                    DataBackup.restartApp(context)
                }
            },
            onDismiss = { importing = null },
        )
    }
    if (undoing) {
        ConfirmDialog(
            title = "Undo last import?",
            text = "Your habits and tasks go back to how they were before the import, and the app will restart. " +
                "Anything changed since the import is lost.",
            confirm = "Undo import",
            onConfirm = {
                undoing = false
                run(done = null) {
                    backup.undoImport()
                    DataBackup.restartApp(context)
                }
            },
            onDismiss = { undoing = false },
        )
    }
}

@Composable
private fun SettingRow(title: String, detail: String, enabled: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .bottomRule(GruvBg2)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, style = dmSans(16, FontWeight.Medium))
        Text(detail, style = dmSans(13, color = GruvFg3, lineHeight = 18))
    }
}

@Composable
private fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = GruvRed) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = GruvBg1,
    )
}
