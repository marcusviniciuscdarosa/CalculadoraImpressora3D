package com.calc3d.app.ui.filaments

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Search
import com.calc3d.app.ui.components.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.calc3d.app.data.ColorSummary
import com.calc3d.app.data.FilamentColor
import com.calc3d.app.domain.BoxLabelParser
import com.calc3d.app.domain.ColorNames
import com.calc3d.app.ui.components.ColorDot
import com.calc3d.app.util.brl

private data class ColorOption(val name: String, val hex: String, val subtitle: String?)

/**
 * Campo de cor por NOME. Ao digitar, abre sugestões com o círculo da cor e o nome ao lado
 * (cores já cadastradas primeiro). Sempre mostra por escrito o tom escolhido.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorNameField(
    name: String, hex: String, onChange: (name: String, hex: String) -> Unit,
    existing: List<ColorSummary>, modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val q = ColorNames.normalize(name)
    val fromExisting = existing.filter { q.isEmpty() || ColorNames.normalize(it.color.name).contains(q) }
        .sortedBy { ColorNames.normalize(it.color.name) }.take(6)
        .map { ColorOption(it.color.name, it.color.hex, "já cadastrada · ${it.color.materialLabel} · ${it.stockG.toInt()} g") }
    val fromPalette = ColorNames.suggest(name).filter { p -> fromExisting.none { ColorNames.normalize(it.name) == ColorNames.normalize(p.name) } }
        .map { ColorOption(it.name, it.hex, null) }
    val options = fromExisting + fromPalette

    ExposedDropdownMenuBox(expanded = expanded && options.isNotEmpty(), onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = name,
            onValueChange = { v ->
                // se o texto bater exatamente com um nome conhecido, já assume o tom dele
                val exact = options.firstOrNull { ColorNames.normalize(it.name) == ColorNames.normalize(v) }
                onChange(v, exact?.hex ?: hex); expanded = true
            },
            label = { Text("Cor *") },
            leadingIcon = { ColorDot(hex, 22) },
            supportingText = { Text("Tom: ${ColorNames.nearest(hex).name}") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = expanded && options.isNotEmpty(), onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 320.dp)) {
            options.forEach { o ->
                DropdownMenuItem(
                    leadingIcon = { ColorDot(o.hex, 28) },
                    text = {
                        Column {
                            Text(o.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            if (o.subtitle != null) Text(o.subtitle, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    onClick = { onChange(o.name, o.hex); expanded = false },
                )
            }
        }
    }
}

/** Campo de marca: sugere as marcas salvas (e conhecidas). Marca nova é salva ao gravar o rolo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrandField(value: String, onChange: (String) -> Unit, saved: List<String>, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    val q = ColorNames.normalize(value)
    val all = (saved + BoxLabelParser.knownBrands).distinctBy { ColorNames.normalize(it) }
    val matches = all.filter { q.isEmpty() || ColorNames.normalize(it).contains(q) }
        .sortedBy { ColorNames.normalize(it) }.take(10)
    val isNew = value.isNotBlank() && all.none { ColorNames.normalize(it) == q }

    ExposedDropdownMenuBox(expanded = expanded && (matches.isNotEmpty() || isNew), onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = value, onValueChange = { onChange(it); expanded = true },
            label = { Text("Marca *") }, singleLine = true,
            supportingText = if (isNew) ({ Text("Marca nova: será salva na sua lista") }) else null,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = expanded && (matches.isNotEmpty() || isNew), onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 300.dp)) {
            if (isNew) DropdownMenuItem(
                leadingIcon = { Icon(Icons.Outlined.Add, null) },
                text = { Text("Adicionar marca “${value.trim()}”") },
                onClick = { onChange(value.trim()); expanded = false },
            )
            matches.forEach { b ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(b)
                            if (b !in saved) Text("sugestão", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    onClick = { onChange(b); expanded = false },
                )
            }
        }
    }
}

/** Busca de cor cadastrada (calculadora). Cada linha: círculo, nome, material, preço médio e estoque. */
@Composable
fun ColorGroupPickerDialog(summaries: List<ColorSummary>, onPick: (ColorSummary) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val q = ColorNames.normalize(query)
    val shown = summaries.filter { q.isEmpty() || ColorNames.normalize(it.color.label + " " + it.brands.joinToString()).contains(q) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Escolher cor") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("Buscar cor, material ou marca") }, leadingIcon = { Icon(Icons.Outlined.Search, null) })
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(shown, key = { it.color.id }) { cs -> ColorRow(cs, Modifier.clickable { onPick(cs) }); HorizontalDivider() }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}

@Composable
fun ColorRow(cs: ColorSummary, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ColorDot(cs.color.hex, 30)
        Column(Modifier.weight(1f)) {
            Text(cs.color.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text("${cs.color.materialLabel} • ${cs.stockG.toInt()} g • ${cs.activeRolls.size} rolo(s)",
                style = MaterialTheme.typography.bodySmall,
                color = if (cs.lowStock) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        cs.pricePerKg?.let { Text("${it.brl()}/kg", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold) }
    }
}

@Suppress("unused") private fun FilamentColor.dummy() = Unit
