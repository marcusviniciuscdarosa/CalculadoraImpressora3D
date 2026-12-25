package com.calc3d.app.ui.calc

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import com.calc3d.app.util.brl
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Image
import com.calc3d.app.ui.components.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.calc3d.app.data.Quote
import com.calc3d.app.data.QuoteStatus
import com.calc3d.app.ui.components.ColorDot
import com.calc3d.app.ui.components.ProjectImage
import com.calc3d.app.util.ThreeMfInfo
import com.calc3d.app.util.hoursLabel
import com.calc3d.app.util.isMakerWorld
import com.calc3d.app.util.trimNum
import java.io.File
import java.util.UUID

fun copyImageToApp(ctx: Context, uri: Uri): String? = runCatching {
    val dir = File(ctx.filesDir, "images").apply { mkdirs() }
    val f = File(dir, "img_${UUID.randomUUID()}.jpg")
    ctx.contentResolver.openInputStream(uri)!!.use { input -> f.outputStream().use { input.copyTo(it) } }
    f.absolutePath
}.getOrNull()

/**
 * Campos de identificação + imagem. Com link do MakerWorld e sem imagem, busca sozinho
 * nome, imagem e versões (não precisa tocar em "Do link").
 */
@Composable
fun ProjectMetaFields(
    name: String, onName: (String) -> Unit,
    description: String, onDescription: (String) -> Unit,
    url: String, onUrl: (String) -> Unit,
    imageUrl: String, onImage: (String) -> Unit,
    onMeta: ((com.calc3d.app.util.WebMeta) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    var fetchUrl by remember { mutableStateOf<String?>(null) }
    var autoTried by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { copyImageToApp(ctx, it) }?.let(onImage)
    }
    // busca automática (com uma pequena pausa enquanto o link é digitado/colado)
    androidx.compose.runtime.LaunchedEffect(url) {
        val u = url.trim()
        if (isMakerWorld(u) && u.startsWith("http") && imageUrl.isBlank() && autoTried != u) {
            kotlinx.coroutines.delay(600)
            autoTried = u; fetchUrl = u
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ProjectImage(imageUrl, Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Image, null, Modifier.size(18.dp)); Text("  Galeria")
                }
                OutlinedButton(onClick = { fetchUrl = url.trim() }, enabled = url.startsWith("http") && fetchUrl == null,
                    modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.CloudDownload, null, Modifier.size(18.dp)); Text("  Do link")
                }
            }
        }
        fetchUrl?.let { u ->
            com.calc3d.app.util.MakerWorldFetcher(u, onResult = { meta ->
                fetchUrl = null
                if (meta.imageUrl.isNotBlank()) onImage(meta.imageUrl)
                if (meta.title.isNotBlank() && name.isBlank()) onName(meta.title)
                onMeta?.invoke(meta)
            }, onGiveUp = { fetchUrl = null })
        }
        OutlinedTextField(name, onName, label = { Text("Nome da peça *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(url, onUrl, label = { Text("URL do MakerWorld") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            trailingIcon = { if (url.isNotEmpty()) IconButton(onClick = { onUrl(""); fetchUrl = null }) { Icon(Icons.Outlined.Close, "Limpar") } },
            supportingText = { Text("Dica: no MakerWorld toque em Compartilhar → Calculadora 3D") })
        OutlinedTextField(description, onDescription, label = { Text("Descrição / observações") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
    }
}

/** Lista para marcar as versões que o item vai manter. */
@Composable
fun VersionChecklist(
    versions: List<com.calc3d.app.data.ProjectVersion>, checked: Set<Long>, onToggle: (Long) -> Unit,
    priceOf: ((com.calc3d.app.data.ProjectVersion) -> Double)? = null,
) {
    Column {
        Text("Versões (arquivos de impressão) — marque as que quer manter:", style = MaterialTheme.typography.labelLarge)
        versions.sortedBy { com.calc3d.app.domain.ColorNames.normalize(it.title) }.forEach { v ->
            Row(Modifier.fillMaxWidth().clickable { onToggle(v.id) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Checkbox(v.id in checked, { onToggle(v.id) })
                ProjectImage(v.imageUrl, Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
                Column(Modifier.weight(1f)) {
                    Text(v.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                    Text(listOfNotNull(
                        v.hours.takeIf { it > 0 }?.hoursLabel(), v.grams.takeIf { it > 0 }?.let { "${it.trimNum()} g" },
                        v.filaments.size.takeIf { it > 1 }?.let { "$it cores" },
                    ).joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                priceOf?.let { Text(it(v).brl(), style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

/** Atualizar com cores trocadas: grava no projeto aberto ou cria uma versão personalizada, deixando o original como está. */
@Composable
fun ColorSwapSaveDialog(
    changes: List<com.calc3d.app.data.ColorChange>, versionTitle: String, suggestedTitle: String,
    onUpdate: () -> Unit, onCreate: (title: String) -> Unit, onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf(suggestedTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Você trocou cores do projeto") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (changes.isEmpty()) Text("As cores originais foram restauradas.")
                changes.forEach { Text("${it.from} → ${it.to}", style = MaterialTheme.typography.titleSmall) }
                HorizontalDivider()
                Text("Criar um projeto novo guarda estas cores como uma versão “Personalizado” do projeto. O original não muda.",
                    style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(title, { title = it }, label = { Text("Nome da nova versão") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                androidx.compose.material3.Button(onClick = { onCreate(title) }, enabled = title.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                    Text("Criar projeto novo")
                }
                HorizontalDivider()
                Text("Atualizar grava as cores e os valores em ${if (versionTitle.isBlank()) "seu projeto" else "“$versionTitle”"}, no lugar dos atuais.",
                    style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = onUpdate, modifier = Modifier.fillMaxWidth()) { Text("Atualizar este projeto") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun SaveProjectDialog(
    initialName: String, initialDescription: String, initialUrl: String, initialImage: String, isUpdate: Boolean,
    onSave: (name: String, description: String, url: String, image: String) -> Unit, onSaveAsNew: (() -> Unit)?,
    onDismiss: () -> Unit,
    onVersions: ((chosen: List<com.calc3d.app.data.ProjectVersion>, linked: Long?) -> Unit)? = null,
) {
    var name by remember { mutableStateOf(initialName) }
    var desc by remember { mutableStateOf(initialDescription) }
    var url by remember { mutableStateOf(initialUrl) }
    var image by remember { mutableStateOf(initialImage) }
    var found by remember { mutableStateOf<com.calc3d.app.util.WebMeta?>(null) }
    var checked by remember { mutableStateOf(setOf<Long>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isUpdate) "Atualizar projeto" else "Salvar no portfólio") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ProjectMetaFields(name, { name = it }, desc, { desc = it }, url, { url = it }, image, { image = it },
                    onMeta = { m -> if (m.versions.size > 1 && onVersions != null) {
                        found = m; checked = setOfNotNull(m.linkedVersionId?.takeIf { id -> m.versions.any { it.id == id } } ?: m.versions.first().id)
                    } })
                found?.let { m ->
                    Spacer(Modifier.height(8.dp))
                    VersionChecklist(m.versions, checked, { id -> checked = if (id in checked) checked - id else checked + id })
                }
            }
        },
        confirmButton = { TextButton(onClick = {
            found?.let { m -> onVersions?.invoke(m.versions.filter { it.id in checked }, m.linkedVersionId) }
            onSave(name, desc, url, image)
        }, enabled = name.isNotBlank()) { Text("Salvar") } },
        dismissButton = {
            Row {
                if (onSaveAsNew != null) TextButton(onClick = onSaveAsNew) { Text("Salvar como novo") }
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        },
    )
}

@Composable
fun AddToQuoteDialog(quotes: List<Quote>, onPick: (quoteId: Long?, newClient: String) -> Unit, onDismiss: () -> Unit) {
    var client by remember { mutableStateOf("") }
    val open = quotes.filter { it.status == QuoteStatus.DRAFT || it.status == QuoteStatus.SENT }
        .sortedBy { com.calc3d.app.domain.ColorNames.normalize(it.clientName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adicionar ao orçamento") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(client, { client = it }, label = { Text("Novo cliente") }, singleLine = true, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onPick(null, client) }, enabled = client.isNotBlank()) {
                        Icon(Icons.Outlined.AddCircleOutline, null); Text(" Criar")
                    }
                }
                if (open.isNotEmpty()) {
                    Text("ou um orçamento em aberto:", style = MaterialTheme.typography.bodySmall)
                    LazyColumn(Modifier.heightIn(max = 280.dp)) {
                        items(open, key = { it.id }) { q ->
                            Column(Modifier.fillMaxWidth().clickable { onPick(q.id, q.clientName) }.padding(vertical = 10.dp)) {
                                Text(q.clientName, style = MaterialTheme.typography.bodyLarge)
                                Text("${q.items().size} item(ns) • ${q.status.label}", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun PlatePickerDialog(info: ThreeMfInfo, onPick: (index: Int, asTray: Boolean) -> Unit, onDismiss: () -> Unit) {
    var tray by remember { mutableStateOf(info.plates.any { it.objectCount > 1 }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(info.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Escolha a placa fatiada:", style = MaterialTheme.typography.bodyMedium)
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(info.plates.size) { i ->
                        val p = info.plates[i]
                        Row(Modifier.fillMaxWidth().clickable { onPick(i, tray) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ProjectImage(p.thumbnailPath ?: "", Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)))
                            Column(Modifier.weight(1f)) {
                                Text("Placa ${p.index} • ${p.objectCount} objeto(s)", style = MaterialTheme.typography.titleSmall)
                                Text("${p.weightG.trimNum()} g • ${p.hours.hoursLabel()}", style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { p.filaments.forEach { ColorDot(it.colorHex, 14) } }
                            }
                        }
                        HorizontalDivider()
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(tray, { tray = it })
                    Text("Tratar como bandeja (vários objetos = peças)")
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

fun looksLikeMakerWorld(url: String) = isMakerWorld(url)

/**
 * Importar link do MakerWorld direto na calculadora: busca os Print Files, você escolhe
 * e o plástico, o tempo e as cores da versão escolhida são preenchidos.
 */
@Composable
fun ImportLinkDialog(vm: com.calc3d.app.ui.MainViewModel, onDismiss: () -> Unit) {
    // sempre começa vazio (não lê a área de transferência)
    var url by remember { mutableStateOf("") }
    var fetching by remember { mutableStateOf(false) }
    var meta by remember { mutableStateOf<com.calc3d.app.util.WebMeta?>(null) }
    var checked by remember { mutableStateOf(setOf<Long>()) }
    var primary by remember { mutableStateOf<Long?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Importar do MakerWorld") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(url, { url = it.trim(); meta = null; fetching = isMakerWorld(url) && url.startsWith("http") },
                    label = { Text("Link do modelo") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    trailingIcon = { if (url.isNotEmpty()) IconButton(onClick = { url = ""; meta = null; fetching = false }) {
                        Icon(Icons.Outlined.Close, "Limpar") } },
                    supportingText = { Text("Cole o link do MakerWorld") })
                if (fetching && meta == null) com.calc3d.app.util.MakerWorldFetcher(url, onResult = { m ->
                    meta = m; fetching = false
                    val linked = m.linkedVersionId?.takeIf { id -> m.versions.any { it.id == id } } ?: m.versions.firstOrNull()?.id
                    primary = linked; checked = setOfNotNull(linked)
                }, onGiveUp = { fetching = false })
                meta?.let { m ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ProjectImage(m.imageUrl, Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)))
                        Text(m.title, style = MaterialTheme.typography.titleSmall)
                    }
                    if (m.versions.isEmpty()) Text("Este modelo não mostrou arquivos de impressão; vou usar só o nome e a imagem.",
                        style = MaterialTheme.typography.bodySmall)
                    else {
                        VersionChecklist(m.versions, checked, { id ->
                            checked = if (id in checked) checked - id else checked + id
                            if (id in checked) primary = id
                        }, priceOf = { v -> vm.versionResult(vm.buildInput(), v).unitPrice })
                        if (checked.size > 1) Text("Vou preencher com “${m.versions.firstOrNull { it.id == primary }?.title ?: ""}”. " +
                            "As outras ficam como versões para trocar depois.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = meta != null, onClick = {
                val m = meta ?: return@TextButton
                vm.edit { it.copy(name = it.name.ifBlank { m.title }, url = url, imageUrl = it.imageUrl.ifBlank { m.imageUrl }) }
                val chosen = m.versions.filter { it.id in checked }
                if (chosen.isNotEmpty()) vm.setCalcVersions(chosen, primary)
                onDismiss()
            }) { Text("Usar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
