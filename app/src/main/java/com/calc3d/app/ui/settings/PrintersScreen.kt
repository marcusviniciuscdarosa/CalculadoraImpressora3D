package com.calc3d.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Print
import com.calc3d.app.ui.components.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.calc3d.app.data.DefaultPrinters
import com.calc3d.app.data.Printer
import com.calc3d.app.data.PrinterStats
import com.calc3d.app.ui.MainViewModel
import com.calc3d.app.ui.components.NumField
import com.calc3d.app.ui.components.Pill
import com.calc3d.app.ui.theme.Positive
import com.calc3d.app.util.brl
import com.calc3d.app.util.date
import com.calc3d.app.util.hoursLabel
import com.calc3d.app.util.pct
import com.calc3d.app.util.toNum
import com.calc3d.app.util.trimNum

/** Minhas impressoras: cadastro e quanto cada uma já imprimiu e lucrou. */
@Composable
fun PrintersScreen(vm: MainViewModel, contentPadding: PaddingValues) {
    val stats by vm.printerStats.collectAsState()
    var editing by remember { mutableStateOf<Printer?>(null) }
    val totalProfit = stats.sumOf { it.profit }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Lucro de todas as impressoras", style = MaterialTheme.typography.labelMedium)
                    Text(totalProfit.brl(), style = MaterialTheme.typography.displaySmall)
                    Text("${stats.sumOf { it.prints }} impressões • ${stats.sumOf { it.pieces }} peças • ${stats.sumOf { it.hours }.hoursLabel()} de impressão",
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        items(stats, key = { it.printer.id }) { st -> PrinterCard(vm, st, onEdit = { editing = st.printer }) }
        item {
            OutlinedButton(onClick = { editing = Printer(name = "", watts = 0.0) }, Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Add, null); Text(" Adicionar impressora")
            }
        }
        item {
            Text("Os contadores somam cada “Registrar impressão” feito num projeto e cada orçamento salvo como Produzido. " +
                "Lucro = valor de venda − custo calculado (filamento, energia, amortização e acessórios).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    editing?.let { p -> PrinterDialog(vm, p, canDelete = p.id != 0L && stats.size > 1, onDismiss = { editing = null }) }
}

@Composable
private fun PrinterCard(vm: MainViewModel, st: PrinterStats, onEdit: () -> Unit) {
    var showJobs by remember { mutableStateOf(false) }
    val p = st.printer
    Card(onClick = onEdit, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Print, null) }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        if (p.isDefault) { Text("  "); Pill("padrão") }
                    }
                    Text("${p.watts.trimNum()} W" + if (p.pricePaid > 0) " • paga ${p.pricePaid.brl()}" else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(st.profit.brl(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        color = if (st.profit >= 0) Positive else MaterialTheme.colorScheme.error)
                    Text("lucro", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat("Impressões", st.prints.toString())
                Stat("Peças", st.pieces.toString())
                Stat("Tempo", st.hours.hoursLabel().ifBlank { "0h" })
                Stat("Faturado", st.revenue.brl())
            }
            st.payback?.let { pb ->
                Column {
                    LinearProgressIndicator(progress = { pb.toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    Text(if (pb >= 1) "Já se pagou (${pb.pct()} do valor da impressora)" else "Já pagou ${pb.pct()} do valor da impressora",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (st.jobs.isNotEmpty()) {
                TextButton(onClick = { showJobs = !showJobs }) {
                    Icon(if (showJobs) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
                    Text(if (showJobs) " Ocultar impressões" else " Ver impressões (${st.jobs.size})")
                }
                if (showJobs) st.jobs.sortedByDescending { it.createdAt }.take(30).forEach { j ->
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(j.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            Text("${j.createdAt.date()} • ${j.pieces} pç • ${j.hours.hoursLabel()}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(j.profit.brl(), style = MaterialTheme.typography.bodyMedium,
                            color = if (j.profit >= 0) Positive else MaterialTheme.colorScheme.error)
                        IconButton(onClick = { vm.deleteJob(j) }) { Icon(Icons.Outlined.Delete, "Apagar registro") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrinterDialog(vm: MainViewModel, p: Printer, canDelete: Boolean, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(p.name) }
    var watts by remember { mutableStateOf(p.watts.trimNum()) }
    var paid by remember { mutableStateOf(p.pricePaid.trimNum()) }
    var isDefault by remember { mutableStateOf(p.isDefault) }
    var confirmDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (p.id == 0L) "Nova impressora" else "Editar impressora") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nome / modelo *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Modelos comuns (preenche a potência):", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DefaultPrinters.sortedBy { it.name.lowercase() }.forEach { pr ->
                        FilterChip(name == pr.name, { name = pr.name; watts = pr.watts.trimNum() }, { Text(pr.name) })
                    }
                }
                NumField("Potência média", watts, { watts = it }, Modifier.fillMaxWidth(), suffix = "W")
                NumField("Valor pago", paid, { paid = it }, Modifier.fillMaxWidth(), suffix = "R$",
                    supporting = "Opcional: mostra quanto do valor o lucro já pagou")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Impressora padrão")
                        Text("A potência dela é usada nos cálculos", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(isDefault, { isDefault = it }, enabled = !p.isDefault)
                }
                if (canDelete) TextButton(onClick = { confirmDelete = true }) {
                    Text("Excluir impressora", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && (watts.toNum() ?: 0.0) > 0, onClick = {
                vm.savePrinter(p.copy(name = name.trim(), watts = watts.toNum() ?: 0.0, pricePaid = paid.toNum() ?: 0.0, isDefault = isDefault))
                onDismiss()
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Excluir ${p.name}?") },
        text = { Text("As impressões registradas nela passam para a impressora padrão.") },
        confirmButton = { TextButton(onClick = { vm.deletePrinter(p); confirmDelete = false; onDismiss() }) { Text("Excluir") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
    )
}

/** Seletor de impressora (padrão já escolhida). 0 = a padrão. */
@Composable
fun PrinterPicker(vm: MainViewModel, selected: Long, onSelect: (Long) -> Unit, modifier: Modifier = Modifier) {
    val printers by vm.printers.collectAsState()
    var open by remember { mutableStateOf(false) }
    val current = printers.firstOrNull { it.id == selected } ?: printers.firstOrNull { it.isDefault }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.Print, null, Modifier.size(18.dp))
            Text("  Impressora: ${current?.name ?: "—"}", maxLines = 1)
        }
        DropdownMenu(open, { open = false }) {
            printers.forEach { p ->
                DropdownMenuItem(text = { Text(p.name + if (p.isDefault) " (padrão)" else "") }, onClick = { open = false; onSelect(p.id) })
            }
        }
    }
}

/** Registrar impressão de um projeto: escolhe a impressora e quantas vezes imprimiu. */
@Composable
fun RegisterPrintDialog(vm: MainViewModel, projectName: String, onConfirm: (printerId: Long, times: Int) -> Unit, onDismiss: () -> Unit) {
    val printers by vm.printers.collectAsState()
    var printer by remember { mutableStateOf(printers.firstOrNull { it.isDefault }?.id ?: 0L) }
    var times by remember { mutableStateOf("1") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar impressão") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(projectName, style = MaterialTheme.typography.titleSmall)
                PrinterPicker(vm, printer, { printer = it })
                NumField("Quantas vezes imprimiu", times, { times = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), decimal = false)
                Text("Desconta o filamento do estoque e soma tempo, peças e lucro na impressora.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { FilledTonalButton(onClick = { onConfirm(printer, times.toIntOrNull() ?: 1); onDismiss() }) { Text("Registrar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
