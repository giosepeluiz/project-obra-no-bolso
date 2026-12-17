package de.arqueirover.obranobolso.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SincronizadorDriveLogicTest {
    @Test
    fun deveAtualizarLocal_respeitaVersaoETimestamp() {
        assertTrue(SincronizadorDrive.deveAtualizarLocal(1L, "2026-12-16T08:00:00Z", 2L, "2026-12-16T07:00:00Z"))
        assertFalse(SincronizadorDrive.deveAtualizarLocal(3L, "2026-12-16T08:00:00Z", 2L, "2026-12-16T09:00:00Z"))
        assertTrue(SincronizadorDrive.deveAtualizarLocal(2L, "2026-12-16T08:00:00Z", 2L, "2026-12-16T08:05:00Z"))
        assertFalse(SincronizadorDrive.deveAtualizarLocal(2L, "2026-12-16T08:05:00Z", 2L, "2026-12-16T08:05:00Z"))
    }

    @Test
    fun precisaEnviarObra_evitaLoopQuandoTudoSincronizado() {
        assertFalse(
            SincronizadorDrive.precisaEnviarObra(
                driveObraJsonId = "json-1",
                sincronizadaVersao = 4L,
                versao = 4L,
                temFotoPendente = false,
                temVideoPendente = false,
                temNotaPendente = false,
                temEquipPendente = false,
                temDocPendente = false,
            ),
        )
        assertTrue(
            SincronizadorDrive.precisaEnviarObra(
                driveObraJsonId = "",
                sincronizadaVersao = 4L,
                versao = 4L,
                temFotoPendente = false,
                temVideoPendente = false,
                temNotaPendente = false,
                temEquipPendente = false,
                temDocPendente = false,
            ),
        )
        assertTrue(
            SincronizadorDrive.precisaEnviarObra(
                driveObraJsonId = "json-1",
                sincronizadaVersao = 4L,
                versao = 4L,
                temFotoPendente = true,
                temVideoPendente = false,
                temNotaPendente = false,
                temEquipPendente = false,
                temDocPendente = false,
            ),
        )
    }
}
