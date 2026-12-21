package io.github.kezlab.studytimer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

fun Plan.withSeconds(seconds: Int) =
    if (mode == Mode.Focus) copy(focusSeconds = seconds) else copy(breakSeconds = seconds)

@Composable
fun DurationDialog(plan: Plan, onDismiss: () -> Unit, onApply: (Plan) -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    val minutes = input.toIntOrNull()?.takeIf { it in 1..99 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (plan.mode == Mode.Focus) "집중 시간 설정" else "휴식 시간 설정") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) input = it },
                    placeholder = { Text("1~99") },
                    supportingText = { Text("1분부터 99분까지 설정할 수 있어요.") },
                    suffix = { Text("분") },
                    singleLine = true,
                    label = { Text("시간") },
                    isError = input.isNotEmpty() && minutes == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = { onApply(plan.withSeconds(10)) }) {
                    Text("10초로 체험하기")
                }
            }
        },
        confirmButton = {
            Button(onClick = { minutes?.let { onApply(plan.withSeconds(it * 60)) } },
                enabled = minutes != null) { Text("적용") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
