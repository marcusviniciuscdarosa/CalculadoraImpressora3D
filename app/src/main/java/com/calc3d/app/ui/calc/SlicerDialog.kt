package com.calc3d.app.ui.calc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.calc3d.app.ui.components.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.calc3d.app.domain.ColorNames
import com.calc3d.app.ui.MainViewModel
import com.calc3d.app.ui.SlicerScan
import com.calc3d.app.ui.components.ColorDot
import com.calc3d.app.ui.components.NumField
import com.calc3d.app.util.toNum
import com.calc3d.app.util.trimNum

/**
 * Conferência do que foi lido da tela do fatiador: tempo e, para cada filamento, gramas e a cor
 * cadastrada correspondente (sugerida pela cor do quadradinho; você confirma ou troca).
 */
@Composable
fun SlicerResultDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val scan by vm.slicer.collectAsState()
    val summaries by vm.summaries.collectAsState()
    val active = summaries.filter { !it.color.archived }.sortedBy { ColorNames.normalize(it.color.label) }

    when (val st = scan) {
        SlicerScan.Idle -> return
        SlicerScan.Reading -> AlertDialog(
            onDismissRequest = {}, confirmButton = {},
            title = { Text("Tela do fatiador") },
            text = { Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Text("  Lendo a tabela de filamentos…")
            } },
        )
        is SlicerScan.Failed -> AlertDialog(
            onDismissRequest = { vm.clearSlicer(); onDismiss() },
            title = { Text("Tela do fatiador") }, text = { Text(st.message) },
            confirmButton = { TextButton(onClick = { vm.clearSlicer(); onDismiss() }) { Text("OK") } },
        )
        is SlicerScan.Done -> {
            val res = st.result
            var timeText by remember(st) { mutableStateOf(res.hours?.let { com.calc3d.app.ui.components.hoursToText(it) } ?: "") }
            val grams = remember(st) { mutableStateListOf(*res.filaments.map { it.grams.trimNum() }.toTypedArray()) }
            val chosen = remember(st) { mutableStateListOf(*st.suggested.toTypedArray()) }
            val sum = grams.sumOf { it.toNum() ?: 0.0 }
            AlertDialog(
                onDismissRequest = { vm.clearSlicer(); onDismiss() },
                title = { Text("Resultado do fatiador") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        com.calc3d.app.ui.components.TimeField(timeText, { timeText = it }, Modifier.fillMaxWidth(), big = false, label = "Tempo total")
                        if (res.hours == null) Text("Tempo não encontrado na imagem; informe acima.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error)
                        res.filaments.forEachIndexed { i, f ->
                            HorizontalDivider()
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ColorDot(st.colors.getOrNull(i) ?: "#9E9E9E", 22)
                                Text("Filamento ${f.index}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                NumField("gramas", grams[i], { grams[i] = it }, Modifier.size(width = 120.dp, height = 64.dp), suffix = "g")
                            }
                            ColorChoice(active, chosen[i]) { chosen[i] = it }
                        }
                        HorizontalDivider()
                        Text("Total: ${sum.trimNum()} g" + (res.totalGrams?.let { t ->
                            if (kotlin.math.abs(t - sum) > 0.6) " (o fatiador mostra ${t.trimNum()} g — confira)" else " ✓ confere com o fatiador" } ?: ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Os gramas incluem purga e torre (coluna Total). As cores entram como manuais: dá para editar depois.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                confirmButton = {
                    TextButton(enabled = chosen.all { it != null }, onClick = {
                        val map = linkedMapOf<Long, Double>()
                        chosen.forEachIndexed { i, id -> if (id != null) map[id] = (map[id] ?: 0.0) + (grams[i].toNum() ?: 0.0) }
                        vm.applySlicerResult(com.calc3d.app.util.parseHours(timeText), map)
                        vm.clearSlicer(); onDismiss()
                    }) { Text("Aplicar") }
                },
                dismissButton = { TextButton(onClick = { vm.clearSlicer(); onDismiss() }) { Text("Cancelar") } },
            )
        }
    }
}

/** Escolha da cor cadastrada: círculo + nome (sem depender de distinguir cores). */
@Composable
private fun ColorChoice(options: List<com.calc3d.app.data.ColorSummary>, selected: Long?, onSelect: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val cur = options.firstOrNull { it.color.id == selected }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            if (cur != null) { ColorDot(cur.color.hex, 18); Text("  ${cur.color.label}", maxLines = 1) }
            else Text("Escolher a cor cadastrada", color = MaterialTheme.colorScheme.error)
        }
        DropdownMenu(open, { open = false }) {
            options.forEach { o ->
                DropdownMenuItem(leadingIcon = { ColorDot(o.color.hex, 22) },
                    text = { Column {
                        Text(o.color.name, fontWeight = FontWeight.Medium)
                        Text("${o.color.materialLabel} • ${o.stockG.toInt()} g", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } },
                    onClick = { open = false; onSelect(o.color.id) })
            }
        }
    }
}
