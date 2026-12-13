package com.example.productivity.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.productivity.ui.components.AppIcons
import com.example.productivity.ui.components.PlainIconButton
import com.example.productivity.ui.components.dmMono
import com.example.productivity.ui.components.dmSans
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvFg3

/** Software the app includes, and the licence it comes under (a text in assets/licenses). */
private data class Credit(val name: String, val licence: String, val file: String)

private val credits = listOf(
    Credit("DM Sans", "SIL Open Font License 1.1", "DM-Sans-OFL.txt"),
    Credit("DM Mono", "SIL Open Font License 1.1", "DM-Mono-OFL.txt"),
    Credit("AndroidX, Jetpack Compose, Room, Glance and Kotlin", "Apache License 2.0", "Apache-2.0.txt"),
)

/** The open-source software in the app, each opening its licence's full text. */
@Composable
internal fun LicencesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val credit = credits.firstOrNull { it.file == open }
    BackHandler { if (credit != null) open = null else onBack() }

    Column(modifier.fillMaxSize().background(GruvBg0)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(64.dp).padding(start = 14.dp, end = 14.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlainIconButton(
                AppIcons.ChevronLeft,
                if (credit != null) "Back to licences" else "Back to settings",
                { if (credit != null) open = null else onBack() },
            )
        }
        Text(
            credit?.name ?: "Licences",
            style = dmSans(28, FontWeight.Bold),
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
        )
        if (credit == null) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                credits.forEach { SettingRow(it.name, it.licence) { open = it.file } }
            }
        } else {
            LicenceText(credit.file)
        }
    }
}

@Composable
private fun LicenceText(file: String) {
    val context = LocalContext.current
    val text = remember(file) { context.assets.open("licenses/$file").bufferedReader().use { it.readText() } }
    // The texts are laid out in fixed-width lines, so they scroll sideways rather than rewrap.
    Text(
        text,
        style = dmMono(11, GruvFg3),
        softWrap = false,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
    )
}
