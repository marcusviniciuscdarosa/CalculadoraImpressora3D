package com.calc3d.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.calc3d.app.util.formatMoneyText
import java.io.File

fun parseColor(hex: String): Color = runCatching {
    Color(android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex"))
}.getOrDefault(Color.Gray)

@Composable
fun ColorDot(hex: String, size: Int = 18) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(parseColor(hex))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
    )
}

/**
 * Campo numérico compacto (parâmetros discretos). Em edição mostra só o que foi digitado; fora dela, o valor.
 * Campos em reais ([money]) mostram as casas decimais ao sair: "12" vira "12,00".
 */
@Composable
fun NumField(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    suffix: String? = null, decimal: Boolean = true, supporting: String? = null,
    keyboard: KeyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
    enabled: Boolean = true,
    money: Boolean = suffix?.startsWith("R$") == true || label.startsWith("R$"),
) {
    var focused by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(value) }
    OutlinedTextField(
        value = if (focused) text else if (money) formatMoneyText(value) else value,
        onValueChange = { text = it; onChange(it) }, enabled = enabled,
        modifier = modifier.onFocusChanged { f ->
            if (f.isFocused && !focused) text = value
            focused = f.isFocused
        },
        label = { Text(label, maxLines = 1) },
        suffix = suffix?.let { { Text(it) } },
        supportingText = supporting?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Next),
        textStyle = MaterialTheme.typography.bodyLarge,
    )
}

/** Campo em destaque: os dois valores que mais mudam (plástico e tempo). */
@Composable
fun HeroField(
    label: String, value: String, onChange: (String) -> Unit, suffix: String, icon: ImageVector,
    modifier: Modifier = Modifier, hint: String? = null, keyboard: KeyboardType = KeyboardType.Decimal,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, modifier = modifier, enabled = enabled,
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(disabledTextColor = MaterialTheme.colorScheme.onSurface),
        label = { Text(label) },
        leadingIcon = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        suffix = { Text(suffix, style = MaterialTheme.typography.titleMedium) },
        supportingText = hint?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Next),
        textStyle = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
        shape = RoundedCornerShape(16.dp),
    )
}

/** Seção recolhível (para custos que mudam pouco). */
@Composable
fun CollapsibleCard(
    title: String, subtitle: String? = null, icon: ImageVector? = null,
    initiallyExpanded: Boolean = false, content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val rot by animateFloatAsState(if (expanded) 180f else 0f, label = "rot")
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (subtitle != null) Text(
                    subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
            }
            Icon(Icons.Outlined.ExpandMore, null, Modifier.rotate(rot))
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content()
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier.padding(top = 8.dp, bottom = 4.dp))
}

@Composable
fun ProjectImage(url: String, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val model: Any? = when {
        url.isBlank() -> null
        url.startsWith("/") -> File(url)
        else -> url
    }
    val placeholder: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.ViewInAr, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(40.dp))
        }
    }
    if (model == null) Box(modifier) { placeholder() }
    else SubcomposeAsyncImage(
        model = model, contentDescription = null, modifier = modifier, contentScale = contentScale,
        loading = { placeholder() }, error = { placeholder() },
    )
}

@Composable
fun StatLine(label: String, value: String, strong: Boolean = false, color: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = if (strong) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium, color = color)
    }
}

@Composable
fun Pill(text: String, color: Color = MaterialTheme.colorScheme.secondaryContainer) {
    Text(text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 8.dp, vertical = 2.dp))
}

/** Selo laranja das versões criadas no app com cores trocadas (não existem no MakerWorld). */
@Composable
fun CustomTag(modifier: Modifier = Modifier) {
    Text("Personalizado", fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, color = Color.Black, maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFF9800)).padding(horizontal = 6.dp, vertical = 1.dp))
}

@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.outline)
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
    }
}

/** Horas decimais com precisão de segundos, sem zeros à direita (ex.: 2,5833). */
fun hoursToText(h: Double): String {
    if (h <= 0) return ""
    return String.format(java.util.Locale("pt", "BR"), "%.4f", h).trimEnd('0').trimEnd(',')
}

/** "2h 30m", "45m", "3h". */
fun Double.hmLabel(): String {
    val total = Math.round(this * 60).toInt()
    val h = total / 60; val m = total % 60
    return when { total <= 0 -> ""; h == 0 -> "${m}m"; m == 0 -> "${h}h"; else -> "${h}h ${m}m" }
}

/**
 * Tempo num campo só, com teclado numérico: digite horas decimais ("2,5" ou "2.5").
 * Ao confirmar (ou sair do campo) mostra "2h 30m". Guarda o valor em horas decimais.
 */
@Composable
fun TimeField(
    hours: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    big: Boolean = true, label: String = "Tempo", icon: ImageVector? = null,
) {
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val value = com.calc3d.app.util.parseHours(hours) ?: 0.0
    var focused by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    val shown = if (focused) text else value.hmLabel()
    val style = if (big) MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyLarge
    OutlinedTextField(
        value = shown,
        onValueChange = { v ->
            val clean = v.filter { it.isDigit() || it == ',' || it == '.' }
            text = clean
            onChange(clean.replace('.', ','))
        },
        label = { Text(label, maxLines = 1) },
        leadingIcon = icon?.let { { Icon(it, null, tint = MaterialTheme.colorScheme.primary) } },
        suffix = if (focused) ({ Text("h", style = MaterialTheme.typography.titleMedium) }) else null,
        supportingText = if (big) ({ Text(if (focused) "horas: 2,5 = 2h 30m" else "do fatiador") }) else null,
        singleLine = true, textStyle = style,
        shape = if (big) RoundedCornerShape(16.dp) else androidx.compose.material3.OutlinedTextFieldDefaults.shape,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = modifier.onFocusChanged { f ->
            if (f.isFocused && !focused) text = if (value > 0) hoursToText(value).let { t ->
                // mostra com até 2 casas para editar com conforto (2,5833 -> 2,58)
                String.format(java.util.Locale("pt", "BR"), "%.2f", value).trimEnd('0').trimEnd(',')
            } else ""
            focused = f.isFocused
        },
    )
}

/** Telefone com DDD: teclado numérico e máscara (51) 99999-9999. */
@Composable
fun PhoneField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, label: String = "Telefone / WhatsApp") {
    var tf by androidx.compose.runtime.remember {
        mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(com.calc3d.app.util.formatPhoneBR(value)))
    }
    androidx.compose.runtime.LaunchedEffect(value) {
        val f = com.calc3d.app.util.formatPhoneBR(value)
        if (f != tf.text) tf = androidx.compose.ui.text.input.TextFieldValue(f, androidx.compose.ui.text.TextRange(f.length))
    }
    OutlinedTextField(
        value = tf,
        onValueChange = { v ->
            val f = com.calc3d.app.util.formatPhoneBR(v.text)
            tf = androidx.compose.ui.text.input.TextFieldValue(f, androidx.compose.ui.text.TextRange(f.length))
            onChange(f)
        },
        label = { Text(label) }, placeholder = { Text("(51) 99999-9999") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
        modifier = modifier,
    )
}
