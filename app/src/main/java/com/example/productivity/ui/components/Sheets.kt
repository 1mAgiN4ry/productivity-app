package com.example.productivity.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.productivity.ui.theme.GruvBg0Hard
import com.example.productivity.ui.theme.GruvBg1
import com.example.productivity.ui.theme.GruvFg0
import com.example.productivity.ui.theme.GruvFg4
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog

// Bottom sheets and their building blocks, shared by the Gruvbox screens.

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = GruvBg1,
        contentColor = GruvFg0,
        scrimColor = GruvBg0Hard.copy(alpha = 0.7f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = GruvFg4) },
    ) {
        content()
    }
}

@Composable
internal fun SheetBody(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        content()
    }
}

/** Just a title and a button, e.g. for a new group. */
@Composable
internal fun TitleForm(placeholder: String, buttonLabel: String, onCreate: (String) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    val create = { if (title.isNotBlank()) onCreate(title) }
    TitleField(title, { title = it }, placeholder, onDone = create)
    PrimaryButton(buttonLabel, onClick = create, enabled = title.isNotBlank())
}

@Composable
internal fun TitleField(value: String, onChange: (String) -> Unit, placeholder: String, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(placeholder, color = GruvFg4) },
        singleLine = true,
        textStyle = dmSans(16, FontWeight.Medium),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
    )
    // After the field above is in place, so the request can't come too early.
    LaunchedEffect(Unit) { focus.requestFocus() }
}

/** A dialog with one text field, e.g. renaming a group. */
@Composable
internal fun TextInputDialog(
    heading: String,
    initial: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(heading) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text); onDismiss() }, enabled = text.isNotBlank()) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = GruvBg1,
    )
}
