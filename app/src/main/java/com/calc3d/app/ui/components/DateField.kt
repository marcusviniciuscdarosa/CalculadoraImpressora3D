package com.calc3d.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.calc3d.app.util.date
import com.calc3d.app.util.localToPicker
import com.calc3d.app.util.pickerToLocal

/** Data opcional escolhida no calendário. 0 = sem data. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, value: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier) {
    var picking by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Box(modifier.clickable { picking = true }) {
        // desabilitado só para não abrir o teclado; as cores são as de um campo normal
        OutlinedTextField(
            value = if (value > 0) value.date() else "", onValueChange = {}, enabled = false, singleLine = true,
            modifier = Modifier.fillMaxWidth(), label = { Text(label, maxLines = 1) },
            trailingIcon = {
                if (value > 0) IconButton(onClick = { onChange(0) }) { Icon(Icons.Outlined.Close, "Limpar data") }
                else Icon(Icons.Outlined.CalendarMonth, null)
            },
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = scheme.onSurface, disabledBorderColor = scheme.outline,
                disabledLabelColor = scheme.onSurfaceVariant, disabledTrailingIconColor = scheme.onSurfaceVariant),
        )
    }
    if (picking) {
        val state = rememberDatePickerState(initialSelectedDateMillis = value.takeIf { it > 0 }?.localToPicker())
        DatePickerDialog(
            onDismissRequest = { picking = false }, modifier = Modifier.clearFocusOnTapOutside(),
            confirmButton = {
                TextButton(enabled = state.selectedDateMillis != null, onClick = {
                    state.selectedDateMillis?.let { onChange(it.pickerToLocal()) }; picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancelar") } },
        ) { DatePicker(state) }
    }
}
