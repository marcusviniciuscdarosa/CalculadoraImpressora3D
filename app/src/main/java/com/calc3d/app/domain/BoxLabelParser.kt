package com.calc3d.app.domain

/** O que deu para entender da etiqueta/caixa do rolo. Campos nulos = não encontrado. */
data class LabelGuess(
    val brand: String? = null,
    val material: String? = null,
    val finish: String? = null,
    val color: NamedColor? = null,
    /** Texto da cor como está na etiqueta (ex.: "Silk Silver"). */
    val colorText: String? = null,
    val weightG: Double? = null,
    val diameterMm: Double? = null,
) {
    val isEmpty get() = brand == null && material == null && color == null && weightG == null
}

/**
 * Interpreta o texto reconhecido (OCR) da caixa ou etiqueta do rolo.
 * Ex.: "Silk PLA+ / Silk Silver / Ø1.75mm 1kg / creatorally.com" ->
 *      Creatorally, PLA, Silk, Prata, 1000 g.
 */
object BoxLabelParser {

    val knownBrands = listOf(
        "Bambu Lab", "Creatorally", "Voolt3D", "Masterprint", "Creality", "Print Pulse", "Filamentos 3D Brasil",
        "eSUN", "SUNLU", "Elegoo", "Polymaker", "Anycubic", "Kingroon", "Eryone", "Geeetech", "JAYO", "Overture",
        "Prusament", "3D Fila", "GTMax3D", "3D Lab", "Cliever", "F3D", "Tinmorry", "Hatchbox", "Inland", "Flashforge",
    )

    /** Domínios que aparecem nas caixas mas não são marcas. */
    private val ignoredDomains = setOf("amazon", "mercadolivre", "shopee", "aliexpress", "gmail", "hotmail", "outlook")

    private fun squash(s: String) = ColorNames.normalize(s).replace(Regex("[^a-z0-9]"), "")

    fun parse(text: String, userBrands: List<String> = emptyList()): LabelGuess {
        val flat = text.replace('\n', ' ')
        val brand = detectBrand(text, userBrands)
        val material = Materials.detectMaterial(flat)
        val finish = Materials.detectFinish(flat)

        // Linha que parece a cor: a que contém um nome de cor; preferimos a mais curta (etiqueta)
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        val colorLine = lines.filter { ColorNames.find(it) != null }.minByOrNull { it.length }
        val color = colorLine?.let { ColorNames.find(it) } ?: ColorNames.find(flat)

        val weight = Regex("(\\d+(?:[.,]\\d+)?)\\s?(kg|g)\\b", RegexOption.IGNORE_CASE).findAll(flat)
            .mapNotNull { m ->
                val v = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@mapNotNull null
                if (m.groupValues[2].equals("kg", true)) v * 1000 else v
            }
            .firstOrNull { it in 100.0..10000.0 }
        val diameter = Regex("(1[.,]75|2[.,]85|3[.,]00?)\\s?mm", RegexOption.IGNORE_CASE).find(flat)
            ?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()

        return LabelGuess(brand, material, finish, color, colorLine, weight, diameter)
    }

    fun detectBrand(text: String, userBrands: List<String> = emptyList()): String? {
        val sq = squash(text)
        val candidates = (userBrands + knownBrands).distinctBy { squash(it) }.filter { squash(it).length >= 3 }
        candidates.sortedByDescending { squash(it).length }.firstOrNull { sq.contains(squash(it)) }?.let { return it }
        // site impresso na caixa: "creatorally.com" -> "Creatorally"
        Regex("([a-z0-9-]{3,})\\.(com|com\\.br|net|cn|store)\\b", RegexOption.IGNORE_CASE).findAll(text)
            .map { it.groupValues[1] }
            .firstOrNull { it.lowercase() !in ignoredDomains }
            ?.let { d -> return d.replaceFirstChar { it.uppercase() } }
        return null
    }
}
