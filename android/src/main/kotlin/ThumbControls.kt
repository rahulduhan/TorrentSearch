package io.github.rahulduhan.torrentsearch

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
