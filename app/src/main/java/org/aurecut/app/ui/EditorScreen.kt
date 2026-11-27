@file:OptIn(ExperimentalMaterial3Api::class)

package org.aurecut.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.aurecut.app.AppViewModel
import org.aurecut.app.audio.PlaybackState
import org.aurecut.app.core.EditorState
import org.aurecut.app.core.Effect
import org.aurecut.app.core.Normalizer
import org.aurecut.app.core.TimeFormat
import org.aurecut.app.R

@Composable
fun EditorScreen(vm: AppViewModel) {
    val state = vm.state ?: return
    var showNormalizeDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        Text(
                            TimeFormat.format(state.clip.frames.toDouble() / state.clip.sampleRate, 1),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = vm::onEditorBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        BoxWithConstraints(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            val landscape = maxWidth > maxHeight
            if (landscape) {
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Transport(vm)
                        WaveArea(vm, state, Modifier.fillMaxWidth().weight(1f))
                    }
                    Column(
                        Modifier.width(260.dp).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        EffectToolbar(vm, state, onNormalize = { showNormalizeDialog = true }, landscape = true)
                        SaveButton(vm)
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Transport(vm)
                    WaveArea(vm, state, Modifier.weight(1f).fillMaxWidth())
                    EffectToolbar(vm, state, onNormalize = { showNormalizeDialog = true }, landscape = false)
                    SaveButton(vm)
                }
            }
        }
    }

    if (showNormalizeDialog) {
        NormalizeDialog(
            onConfirm = { db ->
                showNormalizeDialog = false
                vm.applyEffect(Effect.Normalize(db))
            },
            onDismiss = { showNormalizeDialog = false },
        )
    }

    if (vm.showExitConfirm) {
        AlertDialog(
            onDismissRequest = vm::dismissExitConfirm,
            title = { Text(stringResource(R.string.exit_title)) },
            text = { Text(stringResource(R.string.exit_message)) },
            confirmButton = { TextButton(onClick = vm::leaveEditor) { Text(stringResource(R.string.exit_discard)) } },
            dismissButton = { TextButton(onClick = vm::dismissExitConfirm) { Text(stringResource(R.string.exit_stay)) } },
        )
    }

    if (vm.saveOpen) SaveSheet(vm)
}

/** The waveform, zoom buttons to its right, and the overview strip. */
@Composable
private fun WaveArea(vm: AppViewModel, state: EditorState, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WaveformView(
                doc = state,
                view = vm.view,
                selStart = vm.selStart,
                selEnd = vm.selEnd,
                playFrame = vm.playFrame,
                onView = vm::changeView,
                onMoveStart = vm::moveStart,
                onMoveEnd = vm::moveEnd,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            BoxWithConstraints(Modifier.fillMaxHeight()) {
                val scroll = maxHeight < 184.dp
                Column(
                    Modifier
                        .fillMaxHeight()
                        .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                    verticalArrangement = if (scroll) {
                        Arrangement.spacedBy(8.dp)
                    } else {
                        Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
                    },
                ) {
                    FilledTonalIconButton(onClick = { vm.zoomBy(0.5) }) {
                        Icon(Icons.Filled.ZoomOut, contentDescription = stringResource(R.string.zoom_out))
                    }
                    FilledTonalIconButton(onClick = { vm.zoomBy(2.0) }) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = stringResource(R.string.zoom_in))
                    }
                    FilledTonalIconButton(onClick = vm::zoomToSelection) {
                        Icon(Icons.Filled.FitScreen, contentDescription = stringResource(R.string.zoom_selection))
                    }
                    FilledTonalIconButton(onClick = vm::zoomAll) {
                        Icon(Icons.Filled.ZoomOutMap, contentDescription = stringResource(R.string.zoom_all))
                    }
                }
            }
        }
        OverviewStrip(
            doc = state,
            view = vm.view,
            selStart = vm.selStart,
            selEnd = vm.selEnd,
            onView = vm::changeView,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        )
    }
}

/** Play / pause / reset as round icon buttons, pinned to the left edge. Same size as the zoom buttons. */
@Composable
private fun Transport(vm: AppViewModel) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilledTonalIconButton(
            onClick = vm::play,
            enabled = vm.playbackState != PlaybackState.Playing && vm.selEnd > vm.selStart,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(R.string.btn_play))
        }
        FilledTonalIconButton(
            onClick = vm::pausePlay,
            enabled = vm.playbackState == PlaybackState.Playing,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(Icons.Filled.Pause, contentDescription = stringResource(R.string.btn_pause))
        }
        FilledTonalIconButton(
            onClick = vm::resetPlay,
            enabled = vm.playbackState != PlaybackState.Idle,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.btn_reset))
        }
    }
}

@Composable
private fun SaveButton(vm: AppViewModel) {
    Button(onClick = vm::openSave, modifier = Modifier.fillMaxWidth().height(56.dp)) {
        Icon(Icons.Filled.Save, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.btn_save), style = MaterialTheme.typography.titleMedium)
    }
}

/** Effect toolbar: trim edges, normalize, undo, redo.
 * Portrait: two rows of two wide buttons. Landscape: one column of full-width buttons. */
@Composable
private fun EffectToolbar(vm: AppViewModel, state: EditorState, onNormalize: () -> Unit, landscape: Boolean) {
    val hasSelection = vm.selEnd - vm.selStart > state.clip.sampleRate / 1000L // at least 1 ms

    if (landscape) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(
                onClick = { vm.applyEffect(Effect.TrimEdges(vm.selStart, vm.selEnd)) },
                enabled = hasSelection,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Filled.ContentCut, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.effect_trim))
            }
            FilledTonalButton(
                onClick = onNormalize,
                enabled = hasSelection,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.effect_normalize))
            }
            FilledTonalButton(
                onClick = vm::undo,
                enabled = vm.canUndo,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Filled.Undo, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_undo))
            }
            FilledTonalButton(
                onClick = vm::redo,
                enabled = vm.canRedo,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Filled.Redo, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_redo))
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = { vm.applyEffect(Effect.TrimEdges(vm.selStart, vm.selEnd)) },
                enabled = hasSelection,
                modifier = Modifier.weight(1f).height(56.dp),
            ) {
                Icon(Icons.Filled.ContentCut, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.effect_trim), style = MaterialTheme.typography.labelLarge)
            }
            FilledTonalButton(
                onClick = onNormalize,
                enabled = hasSelection,
                modifier = Modifier.weight(1f).height(56.dp),
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.effect_normalize), style = MaterialTheme.typography.labelLarge)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = vm::undo,
                enabled = vm.canUndo,
                modifier = Modifier.weight(1f).height(56.dp),
            ) {
                Icon(Icons.Filled.Undo, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_undo), style = MaterialTheme.typography.labelLarge)
            }
            FilledTonalButton(
                onClick = vm::redo,
                enabled = vm.canRedo,
                modifier = Modifier.weight(1f).height(56.dp),
            ) {
                Icon(Icons.Filled.Redo, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_redo), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Asks for the target peak level in dBFS (default -1), then applies normalization. */
@Composable
private fun NormalizeDialog(onConfirm: (Double) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(formatDb(Normalizer.DEFAULT_TARGET_DB)) }
    val parsed = parseDb(text)
    val valid = parsed != null && parsed in Normalizer.MIN_TARGET_DB..Normalizer.MAX_TARGET_DB

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.normalize)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.normalize_level), maxLines = 1) },
                singleLine = true,
                isError = text.isNotEmpty() && !valid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (valid) onConfirm(parsed!!) }),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(parsed!!) }, enabled = valid) {
                Text(stringResource(R.string.btn_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel)) }
        },
    )
}
