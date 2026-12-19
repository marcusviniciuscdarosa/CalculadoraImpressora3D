package com.calc3d.app.domain

import java.text.Normalizer

/** Cor com nome (para quem não distingue bem as cores, o nome vem sempre junto do círculo). */
data class NamedColor(val name: String, val hex: String, val aliases: List<String> = emptyList())

object ColorNames {
    /** Paleta base em português, com sinônimos (inclusive em inglês, para ler etiquetas). */
    val palette: List<NamedColor> = listOf(
        NamedColor("Preto", "#161616", listOf("black", "negro", "preta", "jet black")),
        NamedColor("Branco", "#FFFFFF", listOf("white", "blanco", "branca", "jade white", "snow white")),
        NamedColor("Cinza", "#8E9089", listOf("gray", "grey", "cinzento", "cinza")),
        NamedColor("Cinza claro", "#C8C8C8", listOf("light gray", "light grey", "silver gray")),
        NamedColor("Cinza escuro", "#545454", listOf("dark gray", "dark grey", "charcoal", "grafite", "graphite")),
        NamedColor("Prata", "#A6A9AA", listOf("silver", "prateado", "prateada")),
        NamedColor("Dourado", "#E4BD68", listOf("gold", "golden", "ouro", "dourada")),
        NamedColor("Cobre", "#B87333", listOf("copper", "bronze")),
        NamedColor("Vermelho", "#C12E1F", listOf("red", "rojo", "vermelha", "scarlet")),
        NamedColor("Vinho", "#7A1F2B", listOf("wine", "bordeaux", "burgundy", "maroon", "bordo")),
        NamedColor("Rosa", "#F5547C", listOf("pink", "rose")),
        NamedColor("Rosa claro", "#F7C6D9", listOf("light pink", "baby pink", "sakura", "rosa bebe")),
        NamedColor("Magenta", "#EC008C", listOf("magenta", "fuchsia", "fucsia", "pink fluor")),
        NamedColor("Laranja", "#FF6A13", listOf("orange", "naranja")),
        NamedColor("Pêssego", "#F8B98B", listOf("peach", "salmon", "salmao", "coral")),
        NamedColor("Amarelo", "#F4EE2A", listOf("yellow", "amarillo", "amarela")),
        NamedColor("Bege", "#E3D5B8", listOf("beige", "sand", "areia", "khaki")),
        NamedColor("Creme", "#F3EBD3", listOf("cream", "ivory", "marfim", "bone", "off white")),
        NamedColor("Marrom", "#6B4E37", listOf("brown", "marron", "chocolate", "cafe", "coffee")),
        NamedColor("Madeira", "#A9845B", listOf("wood", "madeira")),
        NamedColor("Verde", "#00AE42", listOf("green", "verde")),
        NamedColor("Verde escuro", "#1F5D3A", listOf("dark green", "forest green", "verde militar", "army green")),
        NamedColor("Verde limão", "#A6D608", listOf("lime", "lime green", "verde limao", "neon green")),
        NamedColor("Verde menta", "#98E2C6", listOf("mint", "mint green", "menta")),
        NamedColor("Oliva", "#6B7A3A", listOf("olive", "olive green", "verde oliva")),
        NamedColor("Azul", "#0A2989", listOf("blue", "azul")),
        NamedColor("Azul claro", "#5AB4E6", listOf("light blue", "sky blue", "baby blue", "celeste", "azul bebe")),
        NamedColor("Azul marinho", "#1B2A4A", listOf("navy", "navy blue", "marinho")),
        NamedColor("Ciano", "#00B1E1", listOf("cyan", "azul cyan", "azul ciano")),
        NamedColor("Turquesa", "#30C5C0", listOf("turquoise", "teal", "aqua", "tiffany")),
        NamedColor("Roxo", "#5E43B7", listOf("purple", "violet", "violeta", "morado")),
        NamedColor("Lilás", "#B39DDB", listOf("lilac", "lavender", "lavanda", "lilas")),
        NamedColor("Transparente", "#E8F4F8", listOf("clear", "transparent", "translucent", "natural", "translucido")),
    )

    fun normalize(s: String): String =
        Normalizer.normalize(s.lowercase().trim(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")

    /** Sugestões para o texto digitado: nomes que contêm o texto, depois sinônimos. */
    /** Paleta em ordem alfabética. */
    val sorted: List<NamedColor> by lazy { palette.sortedBy { normalize(it.name) } }

    /** Sugestões em ordem alfabética: nomes que contêm o texto, depois os que batem por sinônimo. */
    fun suggest(query: String, limit: Int = 12): List<NamedColor> {
        val q = normalize(query)
        if (q.isEmpty()) return sorted
        val byName = sorted.filter { normalize(it.name).contains(q) }
        val byAlias = sorted.filter { c -> c !in byName && c.aliases.any { normalize(it).contains(q) } }
        return (byName + byAlias).take(limit)
    }

    /** Cor da paleta mais próxima de um hex (para dizer o nome do tom). */
    fun nearest(hex: String): NamedColor = palette.minBy { ColorDistance.distance(it.hex, hex) }

    /** Encontra um nome de cor dentro de um texto livre (etiqueta, descrição). Procura o termo mais longo. */
    fun find(text: String): NamedColor? {
        val t = " " + normalize(text).replace(Regex("[^a-z0-9]+"), " ") + " "
        var best: Pair<NamedColor, Int>? = null
        palette.forEach { c ->
            (c.aliases + c.name).forEach { a ->
                val term = " " + normalize(a).replace(Regex("[^a-z0-9]+"), " ").trim() + " "
                if (t.contains(term) && (best == null || term.length > best!!.second)) best = c to term.length
            }
        }
        return best?.first
    }
}

object ColorDistance {
    private fun rgb(hex: String): IntArray? = runCatching {
        val h = hex.trim().removePrefix("#").take(6)
        intArrayOf(h.substring(0, 2).toInt(16), h.substring(2, 4).toInt(16), h.substring(4, 6).toInt(16))
    }.getOrNull()

    fun distance(a: String, b: String): Double {
        val x = rgb(a) ?: return Double.MAX_VALUE
        val y = rgb(b) ?: return Double.MAX_VALUE
        val rm = (x[0] + y[0]) / 2.0
        val dr = x[0] - y[0]; val dg = x[1] - y[1]; val db = x[2] - y[2]
        return Math.sqrt((2 + rm / 256) * dr * dr + 4.0 * dg * dg + (2 + (255 - rm) / 256) * db * db)
    }
}

/** Materiais e acabamentos: cada combinação é um grupo de cor separado. */
object Materials {
    val materials = listOf("PLA", "PETG", "ABS", "ASA", "TPU", "Nylon", "PC", "HIPS", "PVA").sortedBy { ColorNames.normalize(it) }
    const val STANDARD = "Padrão"
    /** "Padrão" primeiro, os demais em ordem alfabética. */
    val finishes = listOf(STANDARD) + listOf("Matte", "Silk", "Velvet", "Lite", "Glitter", "Mármore", "Wood", "Glow", "CF", "HF", "Multicolor")
        .sortedBy { ColorNames.normalize(it) }

    private val finishWords: List<Pair<String, String>> = listOf(
        "silk" to "Silk", "seda" to "Silk", "sedoso" to "Silk",
        "matte" to "Matte", "mate" to "Matte", "fosco" to "Matte", "matt" to "Matte",
        "velvet" to "Velvet", "aveludado" to "Velvet",
        "lite" to "Lite",
        "glitter" to "Glitter", "sparkle" to "Glitter", "galaxy" to "Glitter",
        "marble" to "Mármore", "marmore" to "Mármore",
        "wood" to "Wood",
        "glow" to "Glow", "fosforescente" to "Glow",
        "cf" to "CF", "carbon" to "CF", "carbono" to "CF",
        "hf" to "HF",
        "multicolor" to "Multicolor", "rainbow" to "Multicolor", "dual" to "Multicolor", "tri color" to "Multicolor",
    )

    private val materialWords: List<Pair<String, String>> = listOf(
        "tpu" to "TPU", "petg" to "PETG", "abs" to "ABS", "asa" to "ASA", "nylon" to "Nylon",
        "hips" to "HIPS", "pva" to "PVA", "pc" to "PC", "pla" to "PLA",
    )

    private fun tokens(s: String) = " " + ColorNames.normalize(s).replace("+", " ").replace(Regex("[^a-z0-9]+"), " ") + " "

    fun detectMaterial(text: String): String? {
        val t = tokens(text)
        return materialWords.firstOrNull { t.contains(" ${it.first} ") }?.second
    }

    fun detectFinish(text: String): String? {
        val t = tokens(text)
        return finishWords.firstOrNull { t.contains(" ${it.first} ") }?.second
    }

    /** "PLA Matte" -> (PLA, Matte); "PETG" -> (PETG, Padrão). */
    fun split(legacy: String): Pair<String, String> =
        (detectMaterial(legacy) ?: legacy.trim().ifBlank { "PLA" }) to (detectFinish(legacy) ?: STANDARD)

    /** Texto curto usado nos rolos: "PLA" ou "PLA Matte". */
    fun join(material: String, finish: String) = if (finish == STANDARD || finish.isBlank()) material else "$material $finish"
}
