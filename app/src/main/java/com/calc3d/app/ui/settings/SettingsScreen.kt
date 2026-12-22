package com.calc3d.app.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Storefront
import com.calc3d.app.ui.components.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.calc3d.app.data.Accessory
import com.calc3d.app.data.DefaultMaterials
import com.calc3d.app.data.DefaultPrinters
import com.calc3d.app.domain.DiscountTier
import com.calc3d.app.domain.RoundingRule
import com.calc3d.app.ui.MainViewModel
import com.calc3d.app.ui.components.CollapsibleCard
import com.calc3d.app.ui.components.NumField
import com.calc3d.app.util.QuoteExporter
import com.calc3d.app.util.ThreeMfImporter
import com.calc3d.app.util.brl
import com.calc3d.app.util.dateTime
import com.calc3d.app.util.toNum
import com.calc3d.app.util.trimNum
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Só JSON no seletor: esconde APK, 3MF, planilhas etc. */
private val BackupMimeTypes = arrayOf("application/json", "text/json")

/** Campo numérico ligado às configurações, sem brigar com a digitação. */
@Composable
private fun SNum(label: String, value: Double, onCommit: (Double) -> Unit, modifier: Modifier = Modifier.fillMaxWidth(),
                 suffix: String? = null, factor: Double = 1.0, supporting: String? = null) {
    var text by remember { mutableStateOf((value * factor).trimNum()) }
    LaunchedEffect(value) { if (text.toNum()?.div(factor) != value) text = (value * factor).trimNum() }
    NumField(label, text, { t -> text = t; onCommit((t.toNum() ?: 0.0) / factor) }, modifier, suffix = suffix, supporting = supporting)
}

@Composable
private fun SText(label: String, value: String, onCommit: (String) -> Unit, singleLine: Boolean = true) {
    var text by remember { mutableStateOf(value) }
    LaunchedEffect(value) { if (text != value) text = value }
    OutlinedTextField(text, { text = it; onCommit(it) }, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = singleLine)
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: MainViewModel, contentPadding: PaddingValues, onOpenPrinters: () -> Unit = {}) {
    val s by vm.settings.collectAsState()
    val accessories by vm.accessories.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var editAccessory by remember { mutableStateOf<Accessory?>(null) }
    var confirmRestore by remember { mutableStateOf<Uri?>(null) }
    val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val rwFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    // seletor de contas do Android: só para mostrar qual conta Google é usada no backup (não pede permissão)
    val chooseAccount = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        res.data?.getStringExtra(android.accounts.AccountManager.KEY_ACCOUNT_NAME)?.let { acc -> vm.updateSettings { it.copy(backupAccount = acc) } }
    }
    fun askAccount() = chooseAccount.launch(android.accounts.AccountManager.newChooseAccountIntent(
        null, null, arrayOf("com.google"), "Qual conta Google você usa no Google Drive do backup?", null, null, null))
    val chooseBackupFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, rwFlags) }
            vm.setBackupFile(uri, ThreeMfImporter.displayName(ctx, uri))
            if (s.backupAccount.isBlank()) askAccount()
        }
    }
    /** Aceita só arquivos .json; avisa e devolve null para qualquer outro (APK, 3MF, planilha...). */
    fun jsonOnly(uri: Uri?): Uri? {
        if (uri == null) return null
        val name = ThreeMfImporter.displayName(ctx, uri)
        if (!name.endsWith(".json", ignoreCase = true)) {
            vm.toast("“$name” não é um backup. Escolha um arquivo .json da Calculadora 3D (ex.: calc3d-backup.json).")
            return null
        }
        return uri
    }
    val exportCopy = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(vm::exportBackupTo)
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> confirmRestore = jsonOnly(uri) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ---------- Conta e backup ----------
        item {
            CollapsibleCard("Conta Google e backup", if (s.backupUri.isBlank()) "Backup no Drive não configurado"
                else "Último backup: ${if (s.lastBackupAt > 0) s.lastBackupAt.dateTime() else "—"}", Icons.Outlined.Backup, initiallyExpanded = s.backupUri.isBlank()) {
                // conta Google (apenas informativo)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AccountCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text("Conta Google", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(s.backupAccount.ifBlank { "não informada" }, style = MaterialTheme.typography.bodyLarge)
                    }
                    TextButton(onClick = { askAccount() }) { Text(if (s.backupAccount.isBlank()) "Informar" else "Trocar") }
                }
                if (s.backupUri.isNotBlank()) {
                    Text("Arquivo: ${s.backupFileLabel.ifBlank { "calc3d-backup.json" }}", style = MaterialTheme.typography.bodyMedium)
                    if (s.lastBackupError.isNotBlank()) Text("Último erro: ${s.lastBackupError}", color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                }
                Button(onClick = { chooseBackupFile.launch("calc3d-backup.json") }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.CloudUpload, null); Text(if (s.backupUri.isBlank()) "  Escolher pasta no Google Drive" else "  Trocar local do backup")
                }
                if (s.backupUri.isNotBlank()) {
                    SwitchRow("Backup automático", "Todos os dias às 02:00 (quando houver internet)", s.autoBackup) { v -> vm.updateSettings { it.copy(autoBackup = v) } }
                    FilledTonalButton(onClick = vm::backupNow, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Backup, null); Text("  Fazer backup agora") }
                }
                HorizontalDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { restorePicker.launch(BackupMimeTypes) }, Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Restore, null); Text(" Restaurar")
                    }
                    OutlinedButton(onClick = { exportCopy.launch("calc3d-backup-$stamp.json") }, Modifier.weight(1f)) {
                        Icon(Icons.Outlined.FileDownload, null); Text(" Exportar cópia")
                    }
                }
                Text("O backup automático do Android (conta Google) também guarda os dados do app.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // ---------- Impressoras ----------
        item {
            val stats by vm.printerStats.collectAsState()
            val def = stats.firstOrNull { it.printer.isDefault }
            androidx.compose.material3.Card(onClick = onOpenPrinters,
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Print, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Impressoras", style = MaterialTheme.typography.titleSmall)
                        Text("${stats.size} cadastrada(s) • padrão: ${def?.printer?.name ?: "—"} • lucro ${stats.sumOf { it.profit }.brl()}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
                }
            }
        }

        // ---------- Padrões de cálculo ----------
        item {
            val p = s.params
            CollapsibleCard("Padrões de cálculo", "${s.printerName} • ${p.energyTariff.brl()}/kWh • margem ${(p.margin * 100).toInt()}%", Icons.Outlined.Bolt) {
                Text("Impressora padrão: ${s.printerName} (${p.printerWatts.trimNum()} W) — troque em Impressoras.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SNum("Tarifa de energia", p.energyTariff, { v -> vm.updateSettings { it.copy(params = it.params.copy(energyTariff = v)) } }, suffix = "R$/kWh")
                Text("Material padrão (quando não escolher cores)", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DefaultMaterials.sortedBy { it.name.lowercase() }.forEach { m ->
                        FilterChip(s.defaultMaterial == m.name, { vm.updateSettings { it.copy(defaultMaterial = m.name, params = it.params.copy(defaultPricePerKg = m.pricePerKg)) } },
                            { Text("${m.name} · ${m.pricePerKg.toInt()}") })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SNum("Preço padrão", p.defaultPricePerKg, { v -> vm.updateSettings { it.copy(params = it.params.copy(defaultPricePerKg = v)) } }, Modifier.weight(1f), "R$/kg")
                    SNum("Taxa de falha", p.failureRate, { v -> vm.updateSettings { it.copy(params = it.params.copy(failureRate = v)) } }, Modifier.weight(1f), "%", 100.0)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SNum("Mão de obra", p.laborPerHour, { v -> vm.updateSettings { it.copy(params = it.params.copy(laborPerHour = v)) } }, Modifier.weight(1f), "R$/h")
                    SNum("Margem", p.margin, { v -> vm.updateSettings { it.copy(params = it.params.copy(margin = v)) } }, Modifier.weight(1f), "%", 100.0)
                }
                SNum("Outros custos fixos por impressão", p.otherFixedPerPrint, { v -> vm.updateSettings { it.copy(params = it.params.copy(otherFixedPerPrint = v)) } }, suffix = "R$")
                HorizontalDivider()
                Text("Amortização da impressora", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SNum("Valor pago", s.printerPricePaid, { v -> vm.updateSettings { it.copy(printerPricePaid = v) } }, Modifier.weight(1f), "R$")
                    SNum("Vida útil", s.printerLifetimeHours, { v -> vm.updateSettings { it.copy(printerLifetimeHours = v) } }, Modifier.weight(1f), "h")
                }
                val suggested = if (s.printerLifetimeHours > 0) s.printerPricePaid / s.printerLifetimeHours else 0.0
                SNum("Amortização usada", p.amortizationPerHour, { v -> vm.updateSettings { it.copy(params = it.params.copy(amortizationPerHour = v)) } },
                    suffix = "R$/h", supporting = "Sugerida: ${suggested.brl()}/h")
                TextButton(onClick = { vm.updateSettings { it.copy(params = it.params.copy(amortizationPerHour = suggested)) } }) { Text("Usar sugerida") }
            }
        }

        // ---------- Acessórios ----------
        item {
            val lowAcc = accessories.filter { it.isLow }
            CollapsibleCard("Acessórios e insumos", "${accessories.size} cadastrados" +
                if (lowAcc.isNotEmpty()) " • ${lowAcc.size} acabando" else "", Icons.Outlined.Extension, initiallyExpanded = lowAcc.isNotEmpty()) {
                if (lowAcc.isNotEmpty()) Text("Acabando: " + lowAcc.joinToString { "${it.name} (${it.stockQty!!.trimNum()} un)" },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                accessories.forEach { a ->
                    Row(Modifier.fillMaxWidth().clickable { editAccessory = a }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(a.name)
                            Text(listOfNotNull(a.description.takeIf { it.isNotBlank() },
                                a.stockQty?.let { "${it.trimNum().ifBlank { "0" }} un em estoque" } ?: "estoque não informado").joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (a.isLow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(a.cost.brl())
                    }
                }
                OutlinedButton(onClick = { editAccessory = Accessory(name = "", cost = 0.0) }) { Icon(Icons.Outlined.Add, null); Text(" Novo acessório") }
            }
        }

        // ---------- Orçamentos ----------
        item {
            CollapsibleCard("Orçamentos", s.businessName.ifBlank { "Defina o nome que aparece no orçamento" }, Icons.AutoMirrored.Outlined.ReceiptLong) {
                SText("Nome do seu negócio", s.businessName, { v -> vm.updateSettings { it.copy(businessName = v) } })
                com.calc3d.app.ui.components.PhoneField(s.businessPhone, { v -> vm.updateSettings { it.copy(businessPhone = v) } }, Modifier.fillMaxWidth())
                SText("Instagram", s.businessInstagram, { v -> vm.updateSettings { it.copy(businessInstagram = v) } })
                SText("Rodapé do orçamento", s.quoteFooter, { v -> vm.updateSettings { it.copy(quoteFooter = v) } }, singleLine = false)
                Text("Arredondamento do total", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(RoundingRule.NONE to "Nenhum", RoundingRule.CENTS_90 to "Final ,90", RoundingRule.HALF to "R$ 0,50", RoundingRule.INTEGER to "Inteiro")
                        .forEach { (r, l) -> FilterChip(s.rounding == r, { vm.updateSettings { it.copy(rounding = r) } }, { Text(l) }) }
                }
            }
        }

        // ---------- Marketplaces ----------
        item {
            CollapsibleCard("Marketplaces", listOfNotNull("Shopee".takeIf { s.shopeeEnabled }, "Mercado Livre".takeIf { s.mercadoLivreEnabled })
                .joinToString().ifBlank { "Desabilitados" }, Icons.Outlined.Storefront) {
                Text("Quando habilitados, a calculadora mostra o preço recomendado já descontando comissões e taxas.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SNum("Lucro desejado nos marketplaces", s.marketplaceProfit ?: s.params.margin,
                    { v -> vm.updateSettings { it.copy(marketplaceProfit = v) } }, suffix = "%", factor = 100.0,
                    supporting = "Sobre o custo. Padrão: a margem da calculadora")
                HorizontalDivider()
                SwitchRow("Shopee", "Comissão por faixa + taxa fixa (2026)", s.shopeeEnabled) { v -> vm.updateSettings { it.copy(shopeeEnabled = v) } }
                if (s.shopeeEnabled) {
                    s.shopee.bands.forEachIndexed { i, b ->
                        Text(b.label, style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SNum("Comissão", b.commission, { v -> vm.updateSettings { st -> st.copy(shopee = st.shopee.copy(bands = st.shopee.bands.toMutableList().also { l -> l[i] = l[i].copy(commission = v) })) } },
                                Modifier.weight(1f), "%", 100.0)
                            SNum("Taxa fixa", b.fixedFee, { v -> vm.updateSettings { st -> st.copy(shopee = st.shopee.copy(bands = st.shopee.bands.toMutableList().also { l -> l[i] = l[i].copy(fixedFee = v) })) } },
                                Modifier.weight(1f), "R$")
                        }
                    }
                    SwitchRow("CPF alto volume", "+${s.shopee.highVolumeCpfExtra.brl()} por item", s.shopee.useHighVolumeCpf) { v ->
                        vm.updateSettings { it.copy(shopee = it.shopee.copy(useHighVolumeCpf = v)) } }
                }
                HorizontalDivider()
                SwitchRow("Mercado Livre", "Clássico/Premium + custo fixo abaixo de R$ 79", s.mercadoLivreEnabled) { v -> vm.updateSettings { it.copy(mercadoLivreEnabled = v) } }
                if (s.mercadoLivreEnabled) {
                    val ml = s.mercadoLivre
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(!ml.usePremium, { vm.updateSettings { it.copy(mercadoLivre = it.mercadoLivre.copy(usePremium = false)) } }, { Text("Clássico") })
                        FilterChip(ml.usePremium, { vm.updateSettings { it.copy(mercadoLivre = it.mercadoLivre.copy(usePremium = true)) } }, { Text("Premium") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SNum("Clássico", ml.classicCommission, { v -> vm.updateSettings { it.copy(mercadoLivre = it.mercadoLivre.copy(classicCommission = v)) } }, Modifier.weight(1f), "%", 100.0)
                        SNum("Premium", ml.premiumCommission, { v -> vm.updateSettings { it.copy(mercadoLivre = it.mercadoLivre.copy(premiumCommission = v)) } }, Modifier.weight(1f), "%", 100.0)
                    }
                    SwitchRow("Minha logística cobra custo fixo", "Flex/envio próprio cobram; Full, Coleta e Agência geralmente não", ml.logisticsChargesFixedFee) { v ->
                        vm.updateSettings { it.copy(mercadoLivre = it.mercadoLivre.copy(logisticsChargesFixedFee = v)) } }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SNum("Custo fixo", ml.fixedFee, { v -> vm.updateSettings { it.copy(mercadoLivre = it.mercadoLivre.copy(fixedFee = v)) } }, Modifier.weight(1f), "R$")
                        SNum("Abaixo de", ml.fixedFeeThreshold, { v -> vm.updateSettings { it.copy(mercadoLivre = it.mercadoLivre.copy(fixedFeeThreshold = v)) } }, Modifier.weight(1f), "R$")
                    }
                    SNum("Frete pago por você acima do limite", ml.freightAboveThreshold, { v -> vm.updateSettings { it.copy(mercadoLivre = it.mercadoLivre.copy(freightAboveThreshold = v)) } },
                        suffix = "R$", supporting = "Acima de R$ 79 o frete grátis é obrigatório")
                    Text("Valores de referência de dez/2026 (custo fixo entre ~R$ 5,65 e R$ 8,75 conforme peso). Confira no painel do vendedor.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // ---------- Dados ----------
        item {
            CollapsibleCard("Dados e exportação", "Histórico da planilha, CSV", Icons.Outlined.History) {
                FilledTonalButton(onClick = vm::importHistory, Modifier.fillMaxWidth()) { Text("Importar 30 simulações da planilha/Access") }
                Text("Traz nome, tipo, quantidade, custo e preço das simulações salvas no Excel para o portfólio.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { scope.launch { QuoteExporter.shareText(ctx, vm.projectsCsv(), "text/csv", "portfolio_$stamp.csv") } }, Modifier.weight(1f)) {
                        Text("CSV portfólio")
                    }
                    OutlinedButton(onClick = { scope.launch { QuoteExporter.shareText(ctx, vm.quotesCsv(), "text/csv", "orcamentos_$stamp.csv") } }, Modifier.weight(1f)) {
                        Text("CSV orçamentos")
                    }
                }
            }
        }

        // ---------- Aparência ----------
        item {
            CollapsibleCard("Aparência", listOf("Sistema", "Claro", "Escuro")[s.themeMode], Icons.Outlined.DarkMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Sistema", "Claro", "Escuro").forEachIndexed { i, l ->
                        FilterChip(s.themeMode == i, { vm.updateSettings { it.copy(themeMode = i) } }, { Text(l) })
                    }
                }
                SwitchRow("Cores do papel de parede (One UI)", "Material You", s.dynamicColor) { v -> vm.updateSettings { it.copy(dynamicColor = v) } }
            }
        }
        item {
            val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
            Text("Calculadora 3D $version • dados salvos só neste aparelho e no seu Google Drive",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp))
        }
    }

    editAccessory?.let { a ->
        var name by remember(a) { mutableStateOf(a.name) }
        var cost by remember(a) { mutableStateOf(a.cost.trimNum()) }
        var desc by remember(a) { mutableStateOf(a.description) }
        var stock by remember(a) { mutableStateOf(a.stockQty?.let { it.trimNum().ifBlank { "0" } } ?: "") }
        var low by remember(a) { mutableStateOf(a.lowStock.trimNum()) }
        AlertDialog(
            onDismissRequest = { editAccessory = null },
            title = { Text(if (a.id == 0L) "Novo acessório" else "Editar acessório") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                NumField("Custo por peça", cost, { cost = it }, Modifier.fillMaxWidth(), suffix = "R$")
                OutlinedTextField(desc, { desc = it }, label = { Text("Descrição") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Em estoque", stock, { stock = it }, Modifier.weight(1f), suffix = "un")
                    NumField("Avisar com", low, { low = it }, Modifier.weight(1f), suffix = "un")
                }
                Text("Vazio = não controlar o estoque deste item. A baixa é de 1 unidade por peça impressa.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (a.id != 0L) TextButton(onClick = { vm.deleteAccessory(a); editAccessory = null }) { Text("Excluir", color = MaterialTheme.colorScheme.error) }
            } },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
                vm.saveAccessory(a.copy(name = name.trim(), cost = cost.toNum() ?: 0.0, description = desc.trim(),
                    stockQty = stock.takeIf { it.isNotBlank() }?.toNum(), lowStock = low.toNum() ?: 0.0)); editAccessory = null
            }) { Text("Salvar") } },
            dismissButton = { TextButton(onClick = { editAccessory = null }) { Text("Cancelar") } },
        )
    }
    confirmRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text("Importar backup") },
            text = { Text("Arquivo: ${ThreeMfImporter.displayName(ctx, uri)}\n\n" +
                "• Adicionar ao app: soma os itens do arquivo ao que você já tem. Nada é apagado e itens repetidos são ignorados.\n\n" +
                "• Substituir tudo: apaga filamentos, projetos, orçamentos e configurações atuais e usa os do arquivo.") },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { vm.mergeFrom(uri); confirmRestore = null }) { Text("Adicionar ao app") }
                    TextButton(onClick = { vm.restore(uri); confirmRestore = null }) {
                        Text("Substituir tudo", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { confirmRestore = null }) { Text("Cancelar") }
                }
            },
        )
    }
}
