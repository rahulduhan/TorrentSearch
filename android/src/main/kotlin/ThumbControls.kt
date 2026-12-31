package io.github.rahulduhan.torrentsearch

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun OptionPill(name: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected, onClick, label = { Text(name) }, shape = CircleShape)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSheet(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit = {}
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        // Reserve space for actions before measuring the scrolling body.
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.67f).padding(horizontal = 20.dp)) {
            ProvideTextStyle(MaterialTheme.typography.titleLarge, title)
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp)) { text() }
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                dismissButton()
                confirmButton()
            }
        }
    }
}

@Composable
fun ChoiceSheet(name: String, close: () -> Unit, options: @Composable ColumnScope.() -> Unit) {
    ActionSheet(close, title = { Text(name) },
        text = { Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), content = options) },
        confirmButton = { TextButton(onClick = close) { Text("Close") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortMenu(model: SearchModel) {
    var open by remember { mutableStateOf(false) }
    FilterChip(selected = false, onClick = { open = true }, shape = CircleShape,
        label = { Text(if (model.descending) "Sort ↓" else "Sort ↑") })
    if (!open) return

    var field by remember { mutableStateOf(model.sort) }
    var descending by remember { mutableStateOf(model.descending) }
    ModalBottomSheet(onDismissRequest = { open = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Text("Sort by", style = MaterialTheme.typography.titleLarge)
                Column(Modifier.selectableGroup()) {
                    listOf(null, SortBy.UPLOAD, SortBy.PEERS).forEach { key ->
                        Row(Modifier.fillMaxWidth().selectable(field == key, role = Role.RadioButton,
                            onClick = { field = key }).heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(field == key, onClick = null)
                            Text(key?.caption ?: "Seeders", Modifier.padding(start = 12.dp))
                        }
                    }
                }
                val dates = field == SortBy.UPLOAD
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptionPill(if (dates) "Newest first" else "Most first", descending) { descending = true }
                    OptionPill(if (dates) "Oldest first" else "Fewest first", !descending) { descending = false }
                }
            }
            Button(onClick = {
                model.changeSort(field, descending)
                open = false
            }, modifier = Modifier.fillMaxWidth()) { Text("Apply") }
        }
    }
}
