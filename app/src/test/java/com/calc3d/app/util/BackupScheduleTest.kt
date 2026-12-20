package com.calc3d.app.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class BackupScheduleTest {
    private fun at(h: Int, m: Int) = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 20, h, m, 0); set(Calendar.MILLISECOND, 0)
    }

    @Test fun proximoBackupAs2DaManha() {
        assertEquals(60L, BackupWorker.delayToNextRun(at(1, 0)))            // 01:00 -> hoje 02:00
        assertEquals(24 * 60L - 30, BackupWorker.delayToNextRun(at(2, 30)))  // 02:30 -> amanhã 02:00
        assertEquals(24 * 60L, BackupWorker.delayToNextRun(at(2, 0)))        // exatamente 02:00 -> amanhã
        assertEquals(5 * 60L, BackupWorker.delayToNextRun(at(21, 0)))        // 21:00 -> 02:00 (5 h)
    }
}
