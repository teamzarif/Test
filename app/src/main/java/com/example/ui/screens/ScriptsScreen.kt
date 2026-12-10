package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.RuntimeModuleSpec
import com.example.data.local.DzScriptEntity
import com.example.firebase.CloudScript
import com.example.ui.DzStudioUiState
import com.example.ui.components.DzGlassCard
import com.example.ui.components.ScriptEditorDialog
import com.example.ui.theme.DzPalette
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun ScriptsScreen(
    state: DzStudioUiState,
    onRunScript: (DzScriptEntity) -> Unit,
    onSaveScript: (id: Long?, title: String, fileName: String, desc: String, code: String, pinned: Boolean) -> Unit,
    onTogglePin: (DzScriptEntity) -> Unit,
    onDeleteScript: (DzScriptEntity) -> Unit,
    onSendToVault: (DzScriptEntity) -> Unit,
    onImportFile: () -> Unit,
    onRunModuleSnippet: (RuntimeModuleSpec) -> Unit,
    onRestoreCloudScript: (CloudScript) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSegment by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var editingScript by remember { mutableStateOf<DzScriptEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    if (showCreateDialog) {
        ScriptEditorDialog(
            initialTitle = "Custom Task",
            initialFileName = "custom_task.py",
            initialDescription = "Created in DZ Team Studio",
            initialCode = "import dz\ndz.banner()\nprint(\"Hello from DZ Team!\")\n",
            isNew = true,
            onDismiss = { showCreateDialog = false },
            onSave = { title, fileName, desc, code ->
                onSaveScript(null, title, fileName, desc, code, false)
                showCreateDialog = false
            }
        )
    }

    editingScript?.let { target ->
        ScriptEditorDialog(
            initialTitle = target.title,
            initialFileName = target.fileName,
            initialDescription = target.description,
            initialCode = target.code,
            isNew = false,
            onDismiss = { editingScript = null },
            onSave = { title, fileName, desc, code ->
                onSaveScript(target.id, title, fileName, desc, code, target.isPinned)
                editingScript = null
            }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Scripts & Modules",
                        style = MaterialTheme.typography.headlineSmall,
                        color = DzPalette.TextPrimary
                    )
                    Text(
                        text = "${state.scripts.size} saved scripts · ${state.modules.size} runtime modules",
                        style = MaterialTheme.typography.bodySmall,
                        color = DzPalette.TextSecondary
                    )
                }

                OutlinedButton(
                    onClick = onImportFile,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("scripts_import_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FileOpen,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import")
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("Saved", "Modules", "Cloud (${state.cloud.cloudScripts.size})").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedSegment == idx,
                        onClick = { selectedSegment = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                        modifier = Modifier.testTag("scripts_segment_$idx")
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = {
                    Text(
                        when (selectedSegment) {
                            0 -> "Search scripts by name or code…"
                            1 -> "Search built-in runtime modules…"
                            else -> "Search cloud-synced scripts…"
                        }
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scripts_search_input")
            )

            if (selectedSegment == 0) {
                val filteredScripts = remember(state.scripts, searchQuery) {
                    val q = searchQuery.trim().lowercase()
                    if (q.isEmpty()) state.scripts
                    else state.scripts.filter {
                        it.title.lowercase().contains(q) ||
                            it.fileName.lowercase().contains(q) ||
                            it.description.lowercase().contains(q)
                    }
                }

                if (filteredScripts.isEmpty()) {
                    DzGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "No matching scripts found",
                                style = MaterialTheme.typography.titleMedium,
                                color = DzPalette.TextPrimary
                            )
                            Text(
                                text = "Tap + to author a new script or import a .py file.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DzPalette.TextSecondary
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 84.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredScripts, key = { it.id }) { script ->
                            DzGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                accentBorder = script.isPinned
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = script.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = DzPalette.TextPrimary
                                        )
                                        Text(
                                            text = "${script.fileName} · ${script.code.lines().size} lines",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Row {
                                        IconButton(
                                            onClick = { onTogglePin(script) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("pin_script_${script.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PushPin,
                                                contentDescription = "Pin script",
                                                tint = if (script.isPinned) MaterialTheme.colorScheme.tertiary else DzPalette.TextMuted
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteScript(script) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("delete_script_${script.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete script",
                                                tint = DzPalette.TextMuted
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = script.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DzPalette.TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = DzPalette.TerminalCanvas,
                                    border = BorderStroke(1.dp, DzPalette.HairlineBorder)
                                ) {
                                    Text(
                                        text = script.code.lines().take(3).joinToString("\n"),
                                        style = TextStyle(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            lineHeight = 16.sp,
                                            color = DzPalette.TextSecondary
                                        ),
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { onRunScript(script) },
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("run_script_${script.id}")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Run")
                                    }
                                    FilledTonalButton(
                                        onClick = { editingScript = script },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("edit_script_${script.id}")
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Edit")
                                    }
                                    OutlinedButton(
                                        onClick = { onSendToVault(script) },
                                        border = BorderStroke(1.dp, DzPalette.HairlineBorder),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("lock_script_${script.id}")
                                    ) {
                                        Icon(Icons.Rounded.Lock, contentDescription = "Encrypt in File Lock", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (selectedSegment == 1) {
                val filteredModules = remember(state.modules, searchQuery) {
                    val q = searchQuery.trim().lowercase()
                    if (q.isEmpty()) state.modules
                    else state.modules.filter {
                        it.name.lowercase().contains(q) ||
                            it.category.lowercase().contains(q) ||
                            it.summary.lowercase().contains(q)
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredModules, key = { it.name }) { mod ->
                        DzGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Extension,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "import ${mod.name}",
                                            style = TextStyle(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 15.sp,
                                                color = DzPalette.TextPrimary
                                            )
                                        )
                                        Text(
                                            text = "${mod.category} · Built-in",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }

                                FilledTonalButton(
                                    onClick = { onRunModuleSnippet(mod) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("run_module_${mod.name}")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Try")
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = mod.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = DzPalette.TextSecondary
                            )
                        }
                    }
                }
            } else {
                val filteredCloud = remember(state.cloud.cloudScripts, searchQuery) {
                    val q = searchQuery.trim().lowercase()
                    if (q.isEmpty()) state.cloud.cloudScripts
                    else state.cloud.cloudScripts.filter {
                        it.title.lowercase().contains(q) ||
                            it.fileName.lowercase().contains(q) ||
                            it.description.lowercase().contains(q)
                    }
                }

                if (filteredCloud.isEmpty()) {
                    DzGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Cloud scripts sync automatically whenever you create, edit, or import a script.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DzPalette.TextSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredCloud, key = { it.id }) { cloudScript ->
                            DzGlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = cloudScript.pinned) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cloudScript.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = DzPalette.TextPrimary
                                        )
                                        Text(
                                            text = "${cloudScript.fileName} · Cloud Synced",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = { onRestoreCloudScript(cloudScript) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("restore_cloud_${cloudScript.id}")
                                    ) {
                                        Text("Load")
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = cloudScript.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DzPalette.TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selectedSegment == 0) {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = DzPalette.ObsidianCanvas,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("new_script_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Create new script")
            }
        }
    }
}
