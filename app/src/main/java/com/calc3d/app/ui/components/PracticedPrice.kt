package com.calc3d.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.calc3d.app.util.brl
import com.calc3d.app.util.toNum
import com.calc3d.app.util.trimNum

/** Preço praticado com o lápis de edição ao lado. */
@Composable
fun EditablePrice(price: Double, style: TextStyle, color: Color = LocalContentColor.current, onEdit: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(price.brl(), Modifier.weight(1f, fill = false), style = style, color = color, maxLines = 1)
        IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Outlined.Edit, "Editar preço praticado", Modifier.size(18.dp), tint = color)
        }
    }
}

/** Define o preço praticado. [current] null = hoje segue o sugerido. onSave(null) = voltar a seguir o sugerido. */
@Composable
fun PracticedPriceDialog(current: Double?, suggested: Double, cost: Double, onSave: (Double?) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current?.trimNum() ?: "") }
    val typed = text.toNum()?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Preço praticado") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField("Preço por peça", text, { text = it }, Modifier.fillMaxWidth(), suffix = "R$",
                    supporting = "Vazio = usa o sugerido, ${suggested.brl()}")
                val profit = (typed ?: suggested) - cost
                StatLine("Custo", cost.brl())
                StatLine("Lucro", profit.brl(), strong = true,
                    color = if (profit < 0) MaterialTheme.colorScheme.error else Color.Unspecified)
            }
        },
        confirmButton = { TextButton(enabled = text.isBlank() || typed != null, onClick = { onSave(typed) }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
