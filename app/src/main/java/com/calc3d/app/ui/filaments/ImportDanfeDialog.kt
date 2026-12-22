package com.calc3d.app.ui.filaments

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import com.calc3d.app.ui.components.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.calc3d.app.data.ColorSummary
import com.calc3d.app.data.colorKey
import com.calc3d.app.domain.DanfeParser
import com.calc3d.app.domain.Materials
import com.calc3d.app.domain.RollDraft
import com.calc3d.app.ui.DanfeState
import com.calc3d.app.ui.MainViewModel
import com.calc3d.app.ui.components.ColorDot
import com.calc3d.app.ui.components.NumField
import com.calc3d.app.util.brl
import com.calc3d.app.util.date
import com.calc3d.app.util.toNum
import com.calc3d.app.util.trimNum

/** Item em edição (números como digitados). */
private data class DraftEdit(val d: RollDraft, val rolls: String, val spool: String) {
    val n: Int get() = rolls.toNum()?.toInt() ?: 0
    val g: Double get() = spool.toNum() ?: 0.0
    val valid: Boolean get() = n in 1..99 && g > 0 && d.brand.isNotBlank() && d.colorName.isNotBlank()
    fun perKg(itemCost: Double) = if (n > 0 && g > 0) itemCost / n / (g / 1000) else 0.0
}

/** Confere os rolos lidos da nota antes de cadastrar. */
@Composable
fun ImportDanfeDialog(vm: MainViewModel) {
    val state by vm.danfe.collectAsState()
    when (val s = state) {
        DanfeState.Idle -> Unit
        DanfeState.Reading -> AlertDialog(
            onDismissRequest = vm::clearDanfe, title = { Text("Importar DANFE") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Text("  Lendo a nota…")
                }
            },
            confirmButton = {}, dismissButton = { TextButton(onClick = vm::clearDanfe) { Text("Cancelar") } },
        )
        is DanfeState.Failed -> AlertDialog(
            onDismissRequest = vm::clearDanfe, title = { Text("Importar DANFE") }, text = { Text(s.message) },
            confirmButton = { TextButton(onClick = vm::clearDanfe) { Text("Fechar") } },
        )
        is DanfeState.Done -> ReviewDialog(vm, s)
    }
}

@Composable
private fun ReviewDialog(vm: MainViewModel, s: DanfeState.Done) {
    val summaries by vm.summaries.collectAsState()
    val brands by vm.brands.collectAsState()
    val nf = s.danfe
    var total by remember(s) { mutableStateOf(nf.total.trimNum()) }
    val items = remember(s) {
        mutableStateListOf<DraftEdit>().apply { addAll(s.drafts.map { DraftEdit(it, it.rolls.toString(), it.spoolG.trimNum()) }) }
    }
    var expanded by remember(s) { mutableStateOf<Int?>(null) }

    val costs = DanfeParser.allocate(total.toNum() ?: 0.0, items.map { it.d.value })
    val chosen = items.indices.filter { items[it].d.include }
    val count = chosen.sumOf { items[it].n }
    val valid = chosen.isNotEmpty() && chosen.all { items[it].valid && costs[it] > 0 }

    AlertDialog(
        onDismissRequest = {}, // não perde a conferência por um toque fora
        title = { Text("Importar DANFE") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(listOfNotNull(nf.issuer.ifBlank { null }, nf.number.ifBlank { null }?.let { "NF-e $it" },
                    nf.issuedAt.takeIf { it > 0 }?.date()).joinToString(" • "), style = MaterialTheme.typography.titleSmall)
                if (s.duplicates > 0) Text("Atenção: já há ${s.duplicates} rolo(s) cadastrado(s) com esta nota. Importar de novo vai duplicar.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                nf.warning?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                NumField("Total pago", total, { total = it }, Modifier.fillMaxWidth(), suffix = "R$",
                    supporting = "Total da nota, com frete, impostos e desconto. É rateado em proporção ao valor de cada item.")
                items.forEachIndexed { i, e ->
                    HorizontalDivider()
                    DraftRow(e, costs[i], expanded == i, summaries, brands.map { it.name },
                        onToggle = { expanded = if (expanded == i) null else i }, onChange = { items[i] = it })
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                vm.importDanfe(nf, chosen.map { i -> items[i].d.copy(rolls = items[i].n, spoolG = items[i].g) to items[i].perKg(costs[i]) })
            }) { Text("Adicionar $count rolo(s)") }
        },
        dismissButton = { TextButton(onClick = vm::clearDanfe) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DraftRow(
    e: DraftEdit, cost: Double, expanded: Boolean, summaries: List<ColorSummary>, brands: List<String>,
    onToggle: () -> Unit, onChange: (DraftEdit) -> Unit,
) {
    val d = e.d
    fun set(n: RollDraft) = onChange(e.copy(d = n))
    val existing = summaries.firstOrNull { it.color.key() == colorKey(d.material, d.finish, d.colorName) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(d.include, { set(d.copy(include = it)) })
            ColorDot(existing?.color?.hex ?: d.hex, 28)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text("${d.colorName.ifBlank { "Informe a cor" }} · ${Materials.join(d.material, d.finish)}", fontWeight = FontWeight.Medium,
                    color = if (d.include && !e.valid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                Text("${e.n} rolo(s) de ${e.g.toInt()} g • ${d.brand}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${e.perKg(cost).brl()}/kg", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                if (d.include && d.colorName.isNotBlank()) Text(if (existing == null) "cor nova" else "soma à cor já cadastrada",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, if (expanded) "Recolher" else "Editar")
        }
        if (expanded) {
            Text("Na nota: ${d.description}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField("Rolos", e.rolls, { onChange(e.copy(rolls = it)) }, Modifier.weight(1f), decimal = false)
                NumField("Peso do rolo", e.spool, { onChange(e.copy(spool = it)) }, Modifier.weight(1f), suffix = "g")
            }
            BrandField(d.brand, { set(d.copy(brand = it)) }, brands)
            ColorNameField(d.colorName, existing?.color?.hex ?: d.hex, { n, h -> set(d.copy(colorName = n, hex = h)) },
                existing = summaries.filter { it.color.material == d.material && it.color.finish == d.finish })
            Text("Material", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Materials.materials.forEach { m -> FilterChip(d.material == m, { set(d.copy(material = m)) }, { Text(m) }) }
            }
            Text("Acabamento", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Materials.finishes.forEach { f -> FilterChip(d.finish == f, { set(d.copy(finish = f)) }, { Text(f) }) }
            }
        }
    }
}
