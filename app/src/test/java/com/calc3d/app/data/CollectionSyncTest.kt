package com.calc3d.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CollectionSyncTest {
    private val url = "https://makerworld.com/pt/collections/123-decoracao"
    private val local = ProjectCollection(id = 1, description = "Decoração")
    private fun project(id: Long, model: Long?, origin: Int, col: Long = 1) = Project(id = id, name = "p$id", collectionId = col,
        collectionOrigin = origin, makerWorldUrl = model?.let { "https://makerworld.com/models/$it" } ?: "")

    @Test fun mesmoNomePrecisaDePergunta() {
        assertEquals(local, CollectionSync.sameName(listOf(local), url, "DECORACAO"))
        assertNull(CollectionSync.sameName(listOf(local), url, "Natal"))
    }

    @Test fun naoPerguntaDeNovoDepoisDeEscolher() {
        // mesclada: a local ganhou o link; separadas: existe outra com o link
        val linked = ProjectCollection(id = 2, description = "Decoração", sourceUrl = "https://makerworld.com/collections/123")
        assertEquals(linked, CollectionSync.linked(listOf(local, linked), url))
        assertNull(CollectionSync.sameName(listOf(local, linked), url, "Decoração"))
        // vinculada a outra coleção do MakerWorld não é candidata a mesclar
        assertNull(CollectionSync.sameName(listOf(local.copy(sourceUrl = "https://makerworld.com/collections/999")), url, "Decoração"))
    }

    @Test fun mesclarBackupNaoJuntaAsSeparadas() {
        val linked = ProjectCollection(id = 2, description = "Decoração", sourceUrl = url)
        val both = listOf(linked, local)
        assertEquals(1L, CollectionSync.matching(both, local.copy(id = 9))?.id)
        assertEquals(2L, CollectionSync.matching(both, linked.copy(id = 9))?.id)
        assertEquals(2L, CollectionSync.matching(listOf(linked), local)?.id)
        assertNull(CollectionSync.matching(listOf(linked), linked.copy(sourceUrl = "https://makerworld.com/collections/999")))
    }

    @Test fun soSaiOQueASincronizacaoPos() {
        val list = listOf(
            project(1, 10, CollectionOrigin.SYNC),     // continua no MakerWorld
            project(2, 20, CollectionOrigin.SYNC),     // saiu de lá
            project(3, 30, CollectionOrigin.MANUAL),   // posto à mão
            project(4, 40, CollectionOrigin.UNKNOWN),  // antigo, sem certeza
            project(5, null, CollectionOrigin.MANUAL),
            project(6, 60, CollectionOrigin.SYNC, col = 7))
        assertEquals(listOf(2L), CollectionSync.leaving(list, 1, setOf(10L)).map { it.id })
    }

    @Test fun mudarDeColecaoAMaoMarcaAOrigem() {
        val p = project(1, 10, CollectionOrigin.SYNC)
        assertEquals(CollectionOrigin.MANUAL, p.placedIn(5).collectionOrigin)
        assertEquals(p, p.placedIn(1))
    }

    @Test fun backupAntigoSoMarcaCriadosPelaSincronizacao() {
        val synced = project(1, 10, 0).copy(tags = "makerworld")
        assertEquals(CollectionOrigin.UNKNOWN, CollectionSync.withLegacyOrigin(synced, setOf(1)).collectionOrigin)
        assertEquals(CollectionOrigin.MANUAL, CollectionSync.withLegacyOrigin(synced, emptySet()).collectionOrigin)
        assertEquals(CollectionOrigin.MANUAL, CollectionSync.withLegacyOrigin(synced.copy(tags = ""), setOf(1)).collectionOrigin)
    }
}
