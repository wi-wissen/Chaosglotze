package net.wi7.chaosglotze.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import net.wi7.chaosglotze.LocalContainer
import net.wi7.chaosglotze.R
import net.wi7.chaosglotze.data.Playables
import net.wi7.chaosglotze.ui.LocalContentEntry
import net.wi7.chaosglotze.ui.LocalLibrary
import net.wi7.chaosglotze.ui.MenuRow
import net.wi7.chaosglotze.ui.QButton
import net.wi7.chaosglotze.ui.QColors
import net.wi7.chaosglotze.ui.QDialog
import net.wi7.chaosglotze.ui.QType
import net.wi7.chaosglotze.ui.languageName
import net.wi7.chaosglotze.update.LocalUpdateController
import net.wi7.chaosglotze.update.UpdatePhase
import net.wi7.chaosglotze.update.UpdateProgressBar
import net.wi7.chaosglotze.update.UpdateUiState
import net.wi7.chaosglotze.update.updateStatusText

@Composable
fun SettingsScreen() {
    val controller = LocalUpdateController.current ?: return
    val state by controller.state.collectAsStateWithLifecycle()
    SettingsContent(state, onCheck = { controller.check(manual = true) }, onInstall = controller::install)
}

@Composable
fun SettingsContent(state: UpdateUiState, onCheck: () -> Unit, onInstall: () -> Unit) {
    val entry = LocalContentEntry.current
    val release = state.release
    Column(Modifier.fillMaxSize().padding(start = 24.dp, top = 46.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.nav_settings), style = QType.rowTitle.copy(fontSize = 25.sp), color = QColors.Foreground)
        AudioLanguages()
        Text(stringResource(R.string.settings_version, state.currentVersion), style = QType.body, color = QColors.Foreground)
        QButton(
            if (release != null) stringResource(R.string.settings_update_install, release.versionName) else stringResource(R.string.settings_update_check),
            { if (!state.busy) { if (release != null) onInstall() else onCheck() } }, Modifier.focusRequester(entry), R.drawable.ic_refresh, primary = release != null,
        )
        updateStatusText(state)?.let { Text(it, style = QType.body, color = QColors.Muted) }
        if (state.phase == UpdatePhase.Downloading) UpdateProgressBar(state.progress, Modifier.widthIn(max = 320.dp))
        Text(stringResource(R.string.settings_about), style = QType.body.copy(lineHeight = 20.sp), color = QColors.Muted, modifier = Modifier.widthIn(max = 520.dp).padding(top = 18.dp))
        Text(stringResource(R.string.settings_links), style = QType.body, color = QColors.Muted)
    }
    LaunchedEffect(Unit) { runCatching { entry.requestFocus() } }
}

@Composable
private fun AudioLanguages() {
    val store = LocalContainer.current.library
    val wanted = LocalLibrary.current.audioLanguages
    var open by remember { mutableStateOf(false) }
    val original = stringResource(R.string.settings_audio_original)
    QButton(stringResource(R.string.settings_audio, wanted.joinToString(", ") { languageName(it) }.ifEmpty { original }), { open = true }, icon = R.drawable.ic_translate)
    if (!open) return
    val focus = remember { FocusRequester() }
    QDialog(stringResource(R.string.settings_audio_title), null, { open = false }, width = 380.dp, initialFocus = focus) {
        MenuRow(original, { store.setAudioLanguages(emptyList()) }, Modifier.focusRequester(focus), toggle = wanted.isEmpty())
        Playables.LANGUAGES.forEach { code ->
            MenuRow(languageName(code), { store.setAudioLanguages(if (code in wanted) wanted - code else wanted + code) }, toggle = code in wanted)
        }
        Text(stringResource(R.string.settings_audio_hint), style = QType.menuSmall, color = QColors.Muted, modifier = Modifier.padding(start = 11.dp, end = 11.dp, top = 8.dp))
    }
}
