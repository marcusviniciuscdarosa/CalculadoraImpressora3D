package com.calc3d.app.ui.calc

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Scale
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.calc3d.app.data.DefaultPrinters
import com.calc3d.app.domain.Breakdown
import com.calc3d.app.domain.CalcResult
import com.calc3d.app.domain.FilamentMode
import com.calc3d.app.domain.MarketplaceEngine
import com.calc3d.app.domain.PrintMode
import com.calc3d.app.ui.MainViewModel
import com.calc3d.app.ui.components.CollapsibleCard
import com.calc3d.app.ui.components.ColorDot
import com.calc3d.app.ui.components.HeroField
import com.calc3d.app.ui.components.NumField
import com.calc3d.app.ui.components.ProjectImage
import com.calc3d.app.ui.components.StatLine
import com.calc3d.app.ui.theme.HeroNumber
import com.calc3d.app.ui.theme.Positive
import com.calc3d.app.util.brl
import com.calc3d.app.util.hoursLabel
import com.calc3d.app.util.num
import com.calc3d.app.util.parseHours
import com.calc3d.app.util.pct
import com.calc3d.app.util.toNum
import com.calc3d.app.util.trimNum

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CalcScreen(vm: MainViewModel, contentPadding: PaddingValues, onSaveRequest: () -> Unit, onQuoteRequest: () -> Unit) {
    val s by vm.calc.collectAsState()
    val r by vm.result.collectAsState()
    val settings by vm.settings.collectAsState()
    val summaries by vm.summaries.collectAsState()
    val accessories by vm.accessories.collectAsState()
    val p = vm.effectiveParams(s, settings)
    val tray = s.mode == PrintMode.TRAY

    Column(Modifier.fillMaxSize().padding(contentPadding).consumeWindowInsets(contentPadding).imePadding()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ---- cabeçalho do projeto em edição ----
            if (s.projectId != null || s.name.isNotBlank() || s.imageUrl.isNotBlank()) item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProjectImage(s.imageUrl, Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(s.name.ifBlank { "Sem nome" }, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text(if (s.projectId != null) "Editando projeto do portfólio" else "Novo cálculo",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (s.versions.any { it.id == s.selectedVersion && it.custom }) com.calc3d.app.ui.components.CustomTag()
                    TextButton(onClick = vm::newCalc) { Text("Novo") }
                }
            }

            // ---- versões do projeto (Print Files) ----
            if (s.versions.size > 1) item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Versão", style = MaterialTheme.typography.labelLarge)
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val ordered = s.versions.sortedBy { com.calc3d.app.domain.ColorNames.normalize(it.title) }
                        items(ordered.size) { i ->
                            val v = ordered[i]
                            FilterChip(selected = v.id == s.selectedVersion, onClick = { vm.selectVersionInCalc(v.id) },
                                label = { Text(v.title, maxLines = 1) },
                                trailingIcon = if (v.custom) ({ com.calc3d.app.ui.components.CustomTag() }) else null)
                        }
                    }
                }
            }

            // ---- modo ----
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = !tray, onClick = { vm.edit { it.copy(mode = PrintMode.SINGLE) } },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        icon = { SegmentedButtonDefaults.Icon(!tray) { Icon(Icons.Outlined.Calculate, null, Modifier.size(18.dp)) } }) { Text("Peça única") }
                    SegmentedButton(selected = tray, onClick = { vm.edit { it.copy(mode = PrintMode.TRAY) } },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        icon = { SegmentedButtonDefaults.Icon(tray) { Icon(Icons.Outlined.GridView, null, Modifier.size(18.dp)) } }) { Text("Bandeja / lote") }
                }
            }

            // ---- DESTAQUE: plástico e tempo ----
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // com cores, o plástico é a soma delas: importadas travam o campo; se todas são manuais
                        // (à mão ou da captura), mudar o total redistribui os gramas na mesma proporção
                        val colorSum = vm.buildInput().filaments.sumOf { it.grams }
                        val perColor = s.selectedFilaments.isNotEmpty() && colorSum > 0
                        val allManual = s.selectedFilaments.isNotEmpty() && s.selectedFilaments.all { it in s.manualColors }
                        var totalEdit by remember { mutableStateOf<TotalEdit?>(null) }
                        // vale só enquanto ninguém mais mexeu nos gramas (nova captura, cor removida, outro projeto…)
                        val editing = totalEdit?.takeIf { it.written == s.colorGrams }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HeroField(
                                label = if (tray) "Plástico bandeja" else "Plástico",
                                value = editing?.text ?: if (perColor) colorSum.trimNum() else s.grams,
                                onChange = { v ->
                                    if (editing != null || (perColor && allManual)) {
                                        val base = editing?.base ?: s.selectedFilaments.associateWith { s.colorGrams[it]?.toNum() ?: 0.0 }
                                        val split = com.calc3d.app.domain.GramsSplit.scale(base, v.toNum() ?: 0.0).mapValues { it.value.trimNum() }
                                        totalEdit = TotalEdit(v, base, s.colorGrams + split)
                                        vm.setManualGrams(split)
                                    } else if (!perColor) vm.edit { it.copy(grams = v) }
                                },
                                enabled = editing != null || !perColor || allManual,
                                suffix = "g", icon = Icons.Outlined.Scale,
                                modifier = Modifier.weight(1f).onFocusChanged { f ->
                                    if (!f.hasFocus) {
                                        // saiu com o campo vazio: volta aos gramas de antes, para não perder a proporção
                                        if (editing != null && (editing.text.toNum() ?: 0.0) <= 0) vm.setManualGrams(editing.base.mapValues { it.value.trimNum() })
                                        totalEdit = null
                                    }
                                },
                                hint = if (perColor) "soma das cores" else "do fatiador",
                            )
                            com.calc3d.app.ui.components.TimeField(s.hours, { v -> vm.edit { it.copy(hours = v) } },
                                Modifier.weight(1f), label = if (tray) "Tempo bandeja" else "Tempo", icon = Icons.Outlined.Schedule)
                        }
                        if (tray) {
                            HeroField(
                                label = "Peças na bandeja", value = s.pieces, onChange = { v -> vm.edit { it.copy(pieces = v.filter(Char::isDigit)) } },
                                suffix = "un", icon = Icons.Outlined.GridView, modifier = Modifier.fillMaxWidth(),
                                keyboard = KeyboardType.Number,
                            )
                        }
                    }
                }
            }

            // ---- filamento ----
            item {
                FilamentCard(vm, s, summaries, p.defaultPricePerKg, r)
            }

            // ---- bandeja: comparação e economia ----
            if (tray) item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f))) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Savings, null, tint = MaterialTheme.colorScheme.tertiary)
                            Spacer(Modifier.width(8.dp))
                            Text("Economia do lote", style = MaterialTheme.typography.titleMedium)
                        }
                        Text("Para comparar, informe a peça impressa sozinha:", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        NumField("1 peça sozinha", s.singleGrams, { v -> vm.edit { it.copy(singleGrams = v) } }, Modifier.fillMaxWidth(), suffix = "g")
                        com.calc3d.app.ui.components.TimeField(s.singleHours, { v -> vm.edit { it.copy(singleHours = v) } },
                            Modifier.fillMaxWidth(), big = false, label = "Tempo sozinha")
                        val t = r.tray
                        if (t != null && t.singleUnitCost > 0) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                                Column {
                                    Text("Você economiza por peça", style = MaterialTheme.typography.bodySmall)
                                    Text(t.savingsPerPiece.brl(), style = HeroNumber, color = if (t.savingsPerPiece >= 0) Positive else MaterialTheme.colorScheme.error)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("−${t.reductionPct.pct()} no custo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("${t.totalSavings.brl()} no lote todo", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            CompareTable(r.unit, t.singleBreakdown)
                            StatLine("Tempo por peça no lote", t.hoursPerPiece.hoursLabel())
                            StatLine("Preço sugerido peça sozinha", t.singleUnitPrice.brl())
                        }
                    }
                }
            }

            // ---- composição do custo ----
            item { BreakdownCard(r) }

            // ---- discretos ----
            item {
                CollapsibleCard("Margem e preço de venda", "Margem ${p.margin.pct()}" +
                        (s.manualPrice.toNum()?.let { " • preço praticado ${it.brl()}" } ?: ""), Icons.Outlined.Percent) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.5, 0.75, 1.0, 1.5, 2.0, 3.0).forEach { m ->
                            FilterChip(selected = kotlin.math.abs(p.margin - m) < 1e-6, onClick = { vm.editParams { it.copy(margin = m) } },
                                label = { Text(m.pct()) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NumField("Margem", (p.margin * 100).trimNum(), { v -> v.toNum()?.let { n -> vm.editParams { it.copy(margin = n / 100) } } },
                            Modifier.weight(1f), suffix = "%")
                        NumField("Preço praticado", s.manualPrice, vm::setCalcPrice, Modifier.weight(1f), suffix = "R$",
                            supporting = "vazio = sugerido")
                    }
                    Text("Decoração 50–100% • Peças técnicas 100–300%", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            item {
                val accTotal = accessories.filter { it.id in s.accessoryIds }.sumOf { it.cost } + s.extraAccessories.sumOf { it.cost }
                val accCount = s.accessoryIds.size + s.extraAccessories.size
                CollapsibleCard("Acessórios / insumos",
                    if (accCount == 0) "Nenhum" else "$accCount item(ns) • ${accTotal.brl()} por peça",
                    Icons.Outlined.Extension) {
                    if (accessories.isEmpty()) Text("Cadastre acessórios em Configurações.", style = MaterialTheme.typography.bodySmall)
                    accessories.forEach { a ->
                        val selected = a.id in s.accessoryIds
                        val lacking = selected && a.stockQty != null && a.stockQty < r.pieces
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(checked = selected, onCheckedChange = { vm.toggleAccessory(a.id) })
                            Column(Modifier.weight(1f)) {
                                Text(a.name, style = MaterialTheme.typography.bodyMedium)
                                Text(when {
                                    lacking -> "faltam ${(r.pieces - a.stockQty!!).trimNum()} un • ${a.stockQty.trimNum().ifBlank { "0" }} em estoque"
                                    a.stockQty != null -> "${a.stockQty.trimNum().ifBlank { "0" }} un em estoque"
                                    else -> a.description
                                }, style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (lacking) FontWeight.Bold else FontWeight.Normal,
                                    color = if (lacking || a.isLow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(a.cost.brl(), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    // itens avulsos deste cálculo
                    s.extraAccessories.forEachIndexed { i, e ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.Extension, null, Modifier.padding(horizontal = 12.dp).size(18.dp),
                                tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f)) {
                                Text(e.name, style = MaterialTheme.typography.bodyMedium)
                                Text("avulso", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(e.cost.brl(), style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { vm.removeExtraAccessory(i) }) { Icon(Icons.Outlined.Close, "Remover") }
                        }
                    }
                    var extraName by remember { mutableStateOf("") }
                    var extraCost by remember { mutableStateOf("") }
                    Text("Item não listado", style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.OutlinedTextField(extraName, { extraName = it }, Modifier.weight(1.4f),
                            label = { Text("Descrição") }, singleLine = true)
                        NumField("Valor", extraCost, { extraCost = it }, Modifier.weight(1f), suffix = "R$")
                        IconButton(enabled = (extraCost.toNum() ?: 0.0) > 0, onClick = {
                            vm.addExtraAccessory(extraName, extraCost.toNum() ?: 0.0); extraName = ""; extraCost = ""
                        }) { Icon(Icons.Outlined.Add, "Adicionar item") }
                    }
                }
            }

            item { ParamsCard(vm, p, s.params != null, settings.printerName) }

            // ---- marketplaces (habilitados em Configurações) ----
            if (settings.shopeeEnabled || settings.mercadoLivreEnabled) item {
                val profit = settings.marketplaceProfit ?: p.margin
                CollapsibleCard("Vender em marketplace", "Lucro desejado ${profit.pct()} sobre o custo", Icons.Outlined.Storefront, initiallyExpanded = true) {
                    if (settings.shopeeEnabled) MarketplaceBlock(MarketplaceEngine.shopee(r.unitCost, profit, settings.shopee))
                    if (settings.mercadoLivreEnabled) MarketplaceBlock(MarketplaceEngine.mercadoLivre(r.unitCost, profit, settings.mercadoLivre))
                    Text("Taxas editáveis em Configurações. Confira sempre o painel oficial do marketplace.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            item {
                CollapsibleCard("Indicadores", "Custo/g ${r.costPerGram.brl()} • markup ${r.markup.num(2)}×", Icons.Outlined.Insights) {
                    StatLine("Custo por grama", r.costPerGram.brl())
                    StatLine("Preço de venda por grama", r.pricePerGram.brl())
                    StatLine("Custo por hora de impressão", r.costPerHour.brl())
                    StatLine("Energia por hora", r.energyPerHour.brl())
                    StatLine("Markup (preço ÷ custo)", "${r.markup.num(2)}×")
                    StatLine("Margem sobre o preço", r.marginOnPrice.pct(1))
                    StatLine("Lucro por hora de máquina", r.profitPerMachineHour.brl())
                    StatLine("Material efetivo", "${r.effectivePricePerKg.brl()}/kg")
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = onSaveRequest, modifier = Modifier.weight(1f).height(52.dp)) {
                        Icon(Icons.Outlined.Save, null); Spacer(Modifier.width(8.dp))
                        Text(if (s.projectId != null) "Atualizar" else "Salvar")
                    }
                    FilledTonalButton(onClick = onQuoteRequest, modifier = Modifier.weight(1f).height(52.dp), enabled = r.unitCost > 0) {
                        Icon(Icons.Outlined.AddShoppingCart, null); Spacer(Modifier.width(8.dp)); Text("Orçamento")
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }

        var editPrice by remember { mutableStateOf(false) }
        ResultBar(r, tray) { editPrice = true }
        if (editPrice) com.calc3d.app.ui.components.PracticedPriceDialog(s.manualPrice.toNum(), r.suggestedPrice, r.unitCost,
            onSave = { vm.setCalcPrice(it?.trimNum() ?: ""); editPrice = false }, onDismiss = { editPrice = false })
    }
}

/** Resumo sempre visível no rodapé. */
@Composable
private fun ResultBar(r: CalcResult, tray: Boolean, onEditPrice: () -> Unit) {
    Card(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("PREÇO PRATICADO", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f))
                com.calc3d.app.ui.components.EditablePrice(r.unitPrice, HeroNumber, MaterialTheme.colorScheme.onPrimary, onEditPrice)
                if (tray) Text("Bandeja: ${r.totalPrice.brl()}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Custo ${r.unitCost.brl()}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimary)
                Text("Sugerido ${r.suggestedPrice.brl()}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimary)
                Text("Lucro ${r.unitProfit.brl()}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary)
                if (tray) Text("Lucro bandeja ${r.totalProfit.brl()}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f))
            }
        }
    }
}

/** Edição do total de plástico: texto digitado, gramas de antes (proporção) e o que foi gravado nas cores. */
private data class TotalEdit(val text: String, val base: Map<Long, Double>, val written: Map<Long, String>)

/**
 * Painel "Cores do projeto": mostra todas as cores que a impressão vai usar e se há estoque.
 * Cores do 3MF / MakerWorld são travadas; as adicionadas à mão ou lidas do fatiador têm gramas editáveis e podem ser
 * removidas. "Padrão" só desativa a lista (nada se perde).
 */
@Composable
private fun FilamentCard(
    vm: MainViewModel, s: com.calc3d.app.ui.CalcState, summaries: List<com.calc3d.app.data.ColorSummary>,
    defaultPrice: Double, r: CalcResult,
) {
    val byId = summaries.associateBy { it.color.id }
    // uma linha por cor do projeto; se foi trocada, mostra a cor do estoque usada no lugar
    val rows = s.selectedFilaments.mapNotNull { id ->
        val swapped = s.colorSwaps[id]?.let { byId[it.to] }
        (swapped ?: byId[id])?.let { ColorRow(id, it, swapped != null) }
    }
    val colors = rows.map { it.cs }.distinctBy { it.color.id }
    val useColors = colors.isNotEmpty() && s.filamentMode != FilamentMode.DEFAULT
    val needs = colors.associate { it.color.id to (r.gramsByFilament[it.color.id] ?: 0.0) }
    val missing = colors.filter { (needs[it.color.id] ?: 0.0) > it.stockG + 0.5 }
    val ok = MaterialTheme.colorScheme.tertiary
    val bad = MaterialTheme.colorScheme.error
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var picking by remember { mutableStateOf(false) }
    var swapping by remember { mutableStateOf<Long?>(null) }
    var showSlicer by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var slicerPhoto by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<android.net.Uri?>(null) }
    val takeSlicer = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { okShot ->
        if (okShot) slicerPhoto?.let { vm.scanSlicer(it); showSlicer = true }
    }
    val pickSlicer = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.scanSlicer(it); showSlicer = true }
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // cabeçalho com o estado geral do estoque
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Palette, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text("Cores do projeto", style = MaterialTheme.typography.titleMedium)
                    Text(if (colors.isEmpty()) "nenhuma cor no projeto" else "${colors.size} cor(es) • ${needs.values.sum().toInt()} g no total",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (colors.isNotEmpty()) {
                    val good = missing.isEmpty()
                    Row(Modifier.clip(RoundedCornerShape(50)).background((if (good) ok else bad).copy(alpha = 0.15f))
                        .padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (good) Icons.Outlined.CheckCircle else Icons.Outlined.Warning, null,
                            tint = if (good) ok else bad, modifier = Modifier.size(16.dp))
                        Text(if (good) " Estoque OK" else " Falta ${missing.size}", style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold, color = if (good) ok else bad)
                    }
                }
            }

            // adicionar cores: à mão ou pela tela do fatiador
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = { picking = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Text(" Cor", maxLines = 1)
                }
                Box(Modifier.weight(1f)) {
                    var menu by remember { mutableStateOf(false) }
                    FilledTonalButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Outlined.Image, "Adicionar pela imagem do fatiador", Modifier.size(20.dp))
                    }
                    androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Fotografar o fatiador") }, leadingIcon = { Icon(Icons.Outlined.CameraAlt, null) },
                            onClick = {
                                menu = false
                                val uri = com.calc3d.app.util.LabelScanner.newPhotoUri(ctx)
                                slicerPhoto = uri
                                runCatching { takeSlicer.launch(uri) }.onFailure { vm.toast("Não consegui abrir a câmera") }
                            })
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Escolher da galeria") }, leadingIcon = { Icon(Icons.Outlined.Image, null) },
                            onClick = {
                                menu = false
                                pickSlicer.launch(androidx.activity.result.PickVisualMediaRequest(
                                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                            })
                    }
                }
            }

            // modo do custo do filamento
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(selected = !useColors, onClick = { vm.edit { it.copy(filamentMode = FilamentMode.DEFAULT) } },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Padrão") }
                SegmentedButton(selected = useColors, enabled = colors.isNotEmpty(),
                    onClick = { vm.edit { it.copy(filamentMode = FilamentMode.PER_COLOR) } },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Média") }
            }
            Text(if (useColors) "Custo de cada cor pelo preço médio dos seus rolos."
                else "Custo pelo filamento padrão" + if (colors.isNotEmpty()) "; as cores abaixo seguem valendo para o estoque." else ".",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (colors.isEmpty()) {
                Text("Importe um .3mf, um link do MakerWorld, fotografe a tela do fatiador ou adicione as cores à mão.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            rows.forEach { row ->
                val cs = row.cs
                val manual = row.id in s.manualColors
                // duas cores do projeto podem virar a mesma cor: o estoque considera a soma, e a linha mostra a parte dela
                val total = needs[cs.color.id] ?: 0.0
                val same = rows.filter { it.cs.color.id == cs.color.id }
                val sameGrams = same.sumOf { s.colorGrams[it.id]?.toNum() ?: 0.0 }
                val need = if (sameGrams > 0) total * (s.colorGrams[row.id]?.toNum() ?: 0.0) / sameGrams else total / same.size
                val short = total > cs.stockG + 0.5
                val after = cs.stockG - total
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (useColors) 1f else 0.55f))
                    .padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(cs.color.hex, 34)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(cs.color.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text(cs.color.materialLabel + if (manual) " • manual" else "", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (row.swapped) Text("no lugar de ${byId[row.id]?.color?.label ?: s.colorSwaps[row.id]?.fromLabel}",
                                style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                        }
                        if (manual) {
                            NumField("gramas", s.colorGrams[row.id] ?: "", { vm.setManualGrams(row.id, it) },
                                Modifier.width(116.dp), suffix = "g")
                            IconButton(onClick = { vm.removeManualColor(row.id) }) {
                                Icon(Icons.Outlined.Close, "Remover ${cs.color.name}")
                            }
                        } else Column(horizontalAlignment = Alignment.End) {
                            Text("${need.toInt()} g", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("necessários", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    // barra: quanto do estoque esta impressão consome
                    val frac = if (cs.stockG > 0) (total / cs.stockG).toFloat().coerceIn(0f, 1f) else 1f
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                        Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(if (short) bad else ok))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (short) Icons.Outlined.Warning else Icons.Outlined.CheckCircle, null,
                            tint = if (short) bad else ok, modifier = Modifier.size(16.dp))
                        Text(if (short) "  faltam ${(-after).toInt()} g • ${cs.stockG.toInt()} g restantes"
                            else "  ${cs.stockG.toInt()} g restantes • sobram ${after.toInt()} g",
                            style = MaterialTheme.typography.bodySmall, fontWeight = if (short) FontWeight.Bold else FontWeight.Normal,
                            color = if (short) bad else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        if (s.projectId != null && row.id in s.projectColors) TextButton(onClick = { swapping = row.id }) { Text("Trocar cor") }
                    }
                }
            }
        }
    }

    swapping?.let { id ->
        val row = rows.firstOrNull { it.id == id }
        val original = byId[id]?.color?.label ?: s.colorSwaps[id]?.fromLabel ?: ""
        ManualColorDialog(
            title = "Trocar $original por",
            empty = "Não há outra cor em estoque.",
            options = summaries.filter { !it.color.archived && it.stockG > 0 && it.color.id != id && it.color.id != row?.cs?.color?.id }
                .sortedBy { com.calc3d.app.domain.ColorNames.normalize(it.color.label) },
            onRestore = if (row?.swapped == true) ({ vm.swapColor(id, id); swapping = null }) else null,
            onPick = { vm.swapColor(id, it); swapping = null },
            onDismiss = { swapping = null },
        )
    }
    if (picking) ManualColorDialog(
        options = summaries.filter { !it.color.archived && it.color.id !in s.selectedFilaments }
            .sortedBy { com.calc3d.app.domain.ColorNames.normalize(it.color.label) },
        onPick = { vm.addManualColor(it); picking = false },
        onDismiss = { picking = false },
    )
    if (showSlicer) SlicerResultDialog(vm) { showSlicer = false }
}

/** Uma cor do projeto (id = a original) e a cor do estoque que será impressa. */
private class ColorRow(val id: Long, val cs: com.calc3d.app.data.ColorSummary, val swapped: Boolean)

/** Lista de cores cadastradas para escolher: círculo, nome, material e estoque. */
@Composable
private fun ManualColorDialog(
    options: List<com.calc3d.app.data.ColorSummary>, onPick: (Long) -> Unit, onDismiss: () -> Unit,
    title: String = "Adicionar cor", empty: String = "Não há outra cor cadastrada para adicionar.", onRestore: (() -> Unit)? = null,
) {
    com.calc3d.app.ui.components.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (options.isEmpty()) Text(empty)
            else LazyColumn {
                items(options.size) { i ->
                    val o = options[i]
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(o.color.id) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(o.color.hex, 30)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(o.color.name, style = MaterialTheme.typography.titleSmall)
                            Text("${o.color.materialLabel} • ${o.stockG.toInt()} g em estoque", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        dismissButton = onRestore?.let { { TextButton(onClick = it) { Text("Voltar à original") } } },
    )
}

private val BarColors = listOf(
    Color(0xFFE65100), Color(0xFFFFB300), Color(0xFF00897B), Color(0xFF5E35B1), Color(0xFF1E88E5), Color(0xFF8D6E63)
)

@Composable
private fun BreakdownCard(r: CalcResult) {
    val b = r.unit
    val parts = listOf("Filamento" to b.filament, "Energia" to b.energy, "Mão de obra" to b.labor,
        "Amortização" to b.amortization, "Acessórios" to b.accessories, "Outros fixos" to b.other)
    val total = b.total
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (r.pieces > 1) "Custo por peça" else "Composição do custo", style = MaterialTheme.typography.titleSmall)
            // barra empilhada
            Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                if (total > 0) parts.forEachIndexed { i, (_, v) ->
                    val w = (v / total).toFloat()
                    if (w > 0.001f) Box(Modifier.weight(w).fillMaxHeight().background(BarColors[i]))
                }
            }
            parts.forEachIndexed { i, (label, v) ->
                if (v > 0.0049) Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(BarColors[i]))
                    Spacer(Modifier.width(8.dp))
                    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(if (total > 0) (v / total).pct() else "", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 12.dp))
                    Text(v.brl(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
                // detalhe do filamento: cada cor com seu custo (por peça)
                if (i == 0 && r.filamentParts.size > 0) r.filamentParts.sortedByDescending { it.cost }.forEach { fp ->
                    Row(Modifier.padding(start = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(fp.colorHex, 14)
                        Text("  ${fp.label}", style = MaterialTheme.typography.bodySmall, maxLines = 1, modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${(fp.grams / r.pieces).trimNum()} g  ", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text((fp.cost / r.pieces).brl(), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            StatLine("Custo total", total.brl(), strong = true)
        }
    }
}

@Composable
private fun CompareTable(lot: Breakdown, single: Breakdown) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)).padding(12.dp)) {
        Row {
            Text("", Modifier.weight(1.3f))
            Text("No lote", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            Text("Sozinha", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
        }
        listOf(
            "Filamento" to (lot.filament to single.filament), "Energia" to (lot.energy to single.energy),
            "Mão de obra" to (lot.labor to single.labor), "Amortização" to (lot.amortization to single.amortization),
            "Acessórios" to (lot.accessories to single.accessories), "Outros fixos" to (lot.other to single.other),
            "Total" to (lot.total to single.total),
        ).forEach { (label, v) ->
            if (v.first > 0.0049 || v.second > 0.0049) Row(Modifier.padding(vertical = 2.dp)) {
                val bold = if (label == "Total") FontWeight.Bold else FontWeight.Normal
                Text(label, Modifier.weight(1.3f), style = MaterialTheme.typography.bodySmall, fontWeight = bold)
                Text(v.first.brl(), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, fontWeight = bold)
                Text(v.second.brl(), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, fontWeight = bold)
            }
        }
    }
}

@Composable
private fun ParamsCard(vm: MainViewModel, p: com.calc3d.app.domain.CostParams, overridden: Boolean, printerName: String) {
    val energy = p.printerWatts / 1000 * p.energyTariff
    CollapsibleCard(
        "Energia, máquina e filamento padrão",
        "${p.printerWatts.trimNum()} W • ${p.energyTariff.brl()}/kWh • falha ${p.failureRate.pct()} • amort. ${p.amortizationPerHour.brl()}/h" +
            if (overridden) " • ajustado" else "",
        Icons.Outlined.Bolt,
    ) {
        Text("Valores que mudam pouco. Alterações valem para este cálculo; salve como padrão se quiser manter.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumField("Potência", p.printerWatts.trimNum(), { v -> v.toNum()?.let { n -> vm.editParams { it.copy(printerWatts = n) } } },
                Modifier.weight(1f), suffix = "W", supporting = printerName.takeIf { it.isNotBlank() })
            NumField("Tarifa", p.energyTariff.trimNum(), { v -> v.toNum()?.let { n -> vm.editParams { it.copy(energyTariff = n) } } },
                Modifier.weight(1f), suffix = "R$/kWh")
        }
        // filamento padrão: média do estoque de PLA (toggle) ou valor fixo do campo
        val avg by vm.stockAverage.collectAsState()
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            StockAverageToggle(avg, p.useStockAverage, { vm.setStockAverage(it) }, Modifier.weight(1f))
            DefaultPriceField(p.defaultPricePerKg, { vm.setDefaultPrice(it) }, Modifier.weight(1f), enabled = !p.useStockAverage)
        }
        Text(if (p.useStockAverage) "Usando a média ponderada de todos os rolos PLA Padrão, Matte e Lite em estoque."
            else "Usando o valor do campo Filamento padrão.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumField("Taxa de falha", (p.failureRate * 100).trimNum(), { v -> v.toNum()?.let { n -> vm.editParams { it.copy(failureRate = n / 100) } } },
                Modifier.weight(1f), suffix = "%")
            NumField("Amortização", p.amortizationPerHour.trimNum(), { v -> vm.editParams { it.copy(amortizationPerHour = v.toNum() ?: 0.0) } },
                Modifier.weight(1f), suffix = "R$/h")
        }
        NumField("Outros custos fixos por impressão", p.otherFixedPerPrint.trimNum(),
            { v -> vm.editParams { it.copy(otherFixedPerPrint = v.toNum() ?: 0.0) } }, Modifier.fillMaxWidth(), suffix = "R$",
            supporting = "Embalagem coletiva, taxa, frete etc. Na bandeja é dividido entre as peças.")
        Text("Energia: ${energy.brl()} por hora", style = MaterialTheme.typography.bodySmall)
        if (overridden) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = vm::resetParams) { Text("Restaurar padrão") }
            FilledTonalButton(onClick = vm::saveParamsAsDefault) { Text("Salvar como padrão") }
        }
    }
}

/** Campo Filamento padrão: vazio ao sair do campo = R$ 90,00 (preenchido automaticamente). */
@Composable
private fun DefaultPriceField(value: Double, onCommit: (Double?) -> Unit, modifier: Modifier, enabled: Boolean) {
    var text by remember { mutableStateOf(value.trimNum()) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(value) { if (!focused && text.toNum() != value) text = value.trimNum() }
    androidx.compose.material3.OutlinedTextField(
        value = if (focused) text else com.calc3d.app.util.formatMoneyText(text),
        onValueChange = { v -> text = v; v.toNum()?.takeIf { it > 0 }?.let { onCommit(it) } },
        label = { Text("Filamento padrão", maxLines = 1) }, suffix = { Text("R$/kg") }, singleLine = true, enabled = enabled,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.onFocusChanged { f ->
            if (focused && !f.isFocused && (text.toNum() ?: 0.0) <= 0) { text = com.calc3d.app.domain.FALLBACK_PRICE_PER_KG.trimNum(); onCommit(null) }
            focused = f.isFocused
        },
    )
}

/** Botão liga/desliga com a média PLA do estoque. Ligado: é o preço usado como filamento padrão. */
@Composable
private fun StockAverageToggle(avg: Double?, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val bg = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
    val fg = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(bg)
            .clickable(enabled = avg != null || on) { onChange(!on) }.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Switch(on, onChange, enabled = avg != null || on,
            modifier = Modifier.padding(end = 8.dp).size(width = 40.dp, height = 24.dp))
        Column {
            Text("Média PLA estoque", style = MaterialTheme.typography.labelMedium, color = fg)
            Text(avg?.let { "${it.brl()}/kg" } ?: "sem estoque", style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold, color = fg)
        }
    }
}

@Composable
private fun MarketplaceBlock(m: com.calc3d.app.domain.MarketplaceResult) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(m.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(m.recommendedPrice.brl(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
        }
        Text("${m.detail} • comissão ${m.commissionPct.pct()}", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        StatLine("Comissão", "− " + m.commission.brl())
        StatLine("Taxa fixa / frete", "− " + m.fixedFees.brl())
        StatLine("Você recebe", m.netReceived.brl())
        StatLine("Lucro real", "${m.profit.brl()} (${m.marginOnCost.pct()})", strong = true,
            color = if (m.profit >= 0) Positive else MaterialTheme.colorScheme.error)
        LinearProgressIndicator(progress = { (m.netReceived / m.consideredPrice).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
    }
}
