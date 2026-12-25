package com.calc3d.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.calc3d.app.domain.CalcInput
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val AppJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/**
 * Grupo de cor: o que você gerencia. Ex.: "Preto · PLA", "Prata · PLA Silk".
 * Material e acabamento separam grupos (PLA ≠ PETG, Matte ≠ Silk).
 */
@Serializable
@Entity(tableName = "colors")
data class FilamentColor(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val material: String = "PLA",
    val finish: String = "Padrão",
    val name: String,
    val hex: String = "#9E9E9E",
    val lowStockG: Double = 150.0,
    val archived: Boolean = false,
) {
    val materialLabel: String get() = com.calc3d.app.domain.Materials.join(material, finish)
    val label: String get() = "$name · $materialLabel"
    fun key() = colorKey(material, finish, name)
}

fun colorKey(material: String, finish: String, name: String) =
    listOf(material, finish, name).joinToString("|") { com.calc3d.app.domain.ColorNames.normalize(it) }

@Serializable
@Entity(tableName = "brands")
data class Brand(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

/** Um rolo físico. Pertence a um grupo de cor (colorId); material/cor são cópias para exibição e backups antigos. */
@Serializable
@Entity(tableName = "filaments")
data class Filament(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val brand: String,
    val material: String = "PLA",
    val colorName: String,
    val colorHex: String = "#9E9E9E",
    val pricePerKg: Double,
    val spoolWeightG: Double = 1000.0,
    val remainingG: Double = 1000.0,
    val lowStockG: Double = 150.0,
    /** true = rolo acabou */
    val archived: Boolean = false,
    @ColumnInfo(defaultValue = "0") val colorId: Long = 0,
    @ColumnInfo(defaultValue = "0") val purchasedAt: Long = 0,
    @ColumnInfo(defaultValue = "") val note: String = "",
) {
    val label: String get() = "$brand $material $colorName".trim()
    val inStock: Boolean get() = !archived && remainingG > 0.5
}

@Serializable
@Entity(tableName = "accessories")
data class Accessory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val cost: Double,
    val description: String = "",
    /** Unidades em estoque; null = estoque não informado (sem controle). */
    val stockQty: Double? = null,
    /** Avisar quando o estoque chegar a este valor. */
    @ColumnInfo(defaultValue = "0") val lowStock: Double = 0.0,
) {
    val isLow: Boolean get() = stockQty != null && stockQty <= lowStock
}

@Serializable
@Entity(tableName = "projects")
data class Project(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val makerWorldUrl: String = "",
    /** URL remota (MakerWorld) ou caminho local (file://) da imagem. */
    val imageUrl: String = "",
    /** Entradas completas do cálculo (JSON). Vazio para itens importados do histórico. */
    val inputJson: String = "",
    val isTray: Boolean = false,
    val pieces: Int = 1,
    val grams: Double = 0.0,
    val hours: Double = 0.0,
    val unitCost: Double = 0.0,
    val unitPrice: Double = 0.0,
    val tags: String = "",
    val imported: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Versões (Print Files do MakerWorld) mantidas neste item. Vazio = item sem versões. */
    @ColumnInfo(defaultValue = "") val versionsJson: String = "",
    /** id da versão em uso (0 = nenhuma). */
    @ColumnInfo(defaultValue = "0") val selectedVersion: Long = 0,
    /** Coleção a que o item pertence (0 = nenhuma). */
    @ColumnInfo(defaultValue = "0") val collectionId: Long = 0,
    /** Quem pôs o item na coleção (CollectionOrigin): você ou a sincronização com o MakerWorld. */
    @ColumnInfo(defaultValue = "0") val collectionOrigin: Int = CollectionOrigin.MANUAL,
) {
    fun input(): CalcInput? = inputJson.takeIf { it.isNotBlank() }?.let {
        runCatching { AppJson.decodeFromString<CalcInput>(it) }.getOrNull()
    }
    fun versions(): List<ProjectVersion> = versionsJson.takeIf { it.isNotBlank() }?.let {
        runCatching { AppJson.decodeFromString<List<ProjectVersion>>(it) }.getOrNull()
    } ?: emptyList()
}

/** Impressora cadastrada. */
@Serializable
@Entity(tableName = "printers")
data class Printer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val watts: Double,
    val pricePaid: Double = 0.0,
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Uma impressão registrada (projeto impresso ou pedido produzido), base dos contadores da impressora. */
@Serializable
@Entity(tableName = "print_jobs")
data class PrintJob(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val printerId: Long,
    val name: String,
    val projectId: Long = 0,
    val quoteId: Long = 0,
    val pieces: Int = 1,
    val hours: Double = 0.0,
    val cost: Double = 0.0,
    val revenue: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val profit: Double get() = revenue - cost
}

/** Coleção de projetos do portfólio (só a descrição). */
@Serializable
@Entity(tableName = "collections")
data class ProjectCollection(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val description: String,
    val createdAt: Long = System.currentTimeMillis(),
    /** Link da coleção no MakerWorld (vazio = coleção criada só no app). */
    @ColumnInfo(defaultValue = "") val sourceUrl: String = "",
    /** Última sincronização com o MakerWorld (0 = nunca). */
    @ColumnInfo(defaultValue = "0") val lastSyncAt: Long = 0,
)

@Serializable
data class VersionFilament(val type: String = "PLA", val color: String = "#9E9E9E", val grams: Double = 0.0)

/**
 * Uma versão do projeto (ex.: "Com entrada para fio de luzes"). Guarda os dados do MakerWorld e,
 * depois de editada na calculadora, o cálculo próprio dela (inputJson) e o último custo/preço.
 */
@Serializable
data class ProjectVersion(
    val id: Long,
    val title: String,
    val imageUrl: String = "",
    val grams: Double = 0.0,
    val hours: Double = 0.0,
    val filaments: List<VersionFilament> = emptyList(),
    val inputJson: String = "",
    val unitCost: Double = 0.0,
    val unitPrice: Double = 0.0,
    /** true = criada no app com cores trocadas (não existe no MakerWorld). */
    val custom: Boolean = false,
) {
    /** Criada no app: os ids do MakerWorld são sempre positivos. */
    val isLocal: Boolean get() = id < 0

    fun input(): CalcInput? = inputJson.takeIf { it.isNotBlank() }?.let {
        runCatching { AppJson.decodeFromString<CalcInput>(it) }.getOrNull()
    }
}

fun List<ProjectVersion>.versionsToJson(): String = if (isEmpty()) "" else AppJson.encodeToString(this)

@Serializable
enum class QuoteStatus(val label: String) {
    DRAFT("Rascunho"), SENT("Enviado"), APPROVED("Aprovado"),
    PRODUCED("Produzido"), DELIVERED("Entregue"), CANCELED("Cancelado")
}

@Serializable
data class QuoteItem(
    val projectId: Long? = null,
    val name: String,
    val imageUrl: String = "",
    val qty: Int = 1,
    val unitCost: Double,
    val unitPrice: Double,
    /** Gramas por peça (para baixa de estoque). Chave = id da cor se byColor, senão id do rolo (versões antigas). */
    val gramsPerPiece: Map<Long, Double> = emptyMap(),
    val byColor: Boolean = false,
    /** Acessórios cadastrados usados por peça (pelo nome), para baixa de estoque. */
    val accessories: List<String> = emptyList(),
    /** Horas de impressão por peça (para o contador da impressora). 0 = desconhecido (itens antigos). */
    val hoursPerPiece: Double = 0.0,
    /** Linhas sobre cores trocadas que este item pôs nas observações para o cliente. */
    val colorNotes: List<String> = emptyList(),
)

@Serializable
@Entity(tableName = "quotes")
data class Quote(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientName: String,
    val clientPhone: String = "",
    val itemsJson: String = "[]",
    val discountPct: Double = 0.0,
    val autoQtyDiscount: Boolean = true,
    val shipping: Double = 0.0,
    val notes: String = "",
    val status: QuoteStatus = QuoteStatus.DRAFT,
    val validDays: Int = 7,
    val stockDeducted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Impressora que produziu o pedido (0 = a padrão). */
    @ColumnInfo(defaultValue = "0") val printerId: Long = 0,
    /** Expectativa de entrega (0 = não informada). */
    @ColumnInfo(defaultValue = "0") val deliveryAt: Long = 0,
) {
    fun items(): List<QuoteItem> = runCatching { AppJson.decodeFromString<List<QuoteItem>>(itemsJson) }.getOrElse { emptyList() }
}

/** Item sem imagem própria usa a imagem atual do projeto dele. [projectImages]: id do projeto → imagem. */
fun List<QuoteItem>.withImages(projectImages: Map<Long, String>): List<QuoteItem> =
    map { if (it.imageUrl.isBlank()) it.copy(imageUrl = projectImages[it.projectId].orEmpty()) else it }

fun List<QuoteItem>.toJson(): String = AppJson.encodeToString(this)

class Converters {
    @TypeConverter fun statusToString(s: QuoteStatus) = s.name
    @TypeConverter fun stringToStatus(s: String) = runCatching { QuoteStatus.valueOf(s) }.getOrDefault(QuoteStatus.DRAFT)
}
