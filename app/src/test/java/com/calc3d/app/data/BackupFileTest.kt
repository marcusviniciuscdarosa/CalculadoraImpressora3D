package com.calc3d.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Confere que o backup gerado a partir da planilha/Access é lido pelo app. */
class BackupFileTest {
    @Test fun backupDaPlanilha() {
        val f = File("../calc3d-backup-planilha.json")
        if (!f.exists()) return
        val b = AppJson.decodeFromString(BackupFile.serializer(), f.readText())
        assertEquals("calc3d", b.app)
        assertEquals(30, b.projects.size)
        assertEquals(30, b.projects.map { it.id }.toSet().size)
        assertTrue(b.projects.all { it.name.isNotBlank() && it.unitPrice > 0 })
        assertEquals(0.97, b.settings.params.energyTariff, 1e-9)
    }

    @Test fun arquivoSoComFilamentos() {
        val f = File("../calc3d-filamentos-compra-2026-12-19.json")
        if (!f.exists()) return
        val b = AppJson.decodeFromString(BackupFile.serializer(), f.readText())
        assertEquals(7, b.filaments.size)
        assertTrue(b.projects.isEmpty() && b.quotes.isEmpty())
        assertEquals(82.96, b.filaments.first { it.colorName == "Preto" }.pricePerKg, 1e-9)
    }

    @Test fun todasAsCompras() {
        val f = File("../calc3d-filamentos-todas-compras.json")
        if (!f.exists()) return
        val b = AppJson.decodeFromString(BackupFile.serializer(), f.readText())
        assertEquals(22, b.filaments.size)
        assertEquals(22, b.filaments.map { Triple(it.brand.lowercase(), it.material.lowercase(), it.colorName.lowercase()) }.toSet().size)
        assertTrue(b.filaments.all { it.pricePerKg > 0 && it.spoolWeightG == 1000.0 })
    }
}
