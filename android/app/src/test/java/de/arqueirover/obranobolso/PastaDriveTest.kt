package de.arqueirover.obranobolso

import de.arqueirover.obranobolso.core.PastasObraDrive
import de.arqueirover.obranobolso.core.RegrasPlanilha
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Link da pasta da planilha e subpastas que o app cria no Drive (iguais às do PC). */
class PastaDriveTest {
    @Test
    fun aceitaSoPastaDoGoogleDriveEmHttps() {
        val ok = "https://drive.google.com/drive/folders/1AbC_dEf-123?usp=sharing"
        assertEquals(ok, RegrasPlanilha.linkPastaDrive(ok))
        assertEquals("https://docs.google.com/document/d/abc", RegrasPlanilha.linkPastaDrive(" https://docs.google.com/document/d/abc "))
    }

    @Test
    fun recusaLinkEstranhoDeProposito() {
        listOf(
            null,
            "",
            "http://drive.google.com/drive/folders/x",
            "https://drive.google.com.exemplo.net/drive/folders/x",
            "https://exemplo.net/drive.google.com",
            "https://usuario:senha@drive.google.com/drive/folders/x",
            "javascript:alert(1)",
            "file:///sdcard/x",
            "drive.google.com/drive/folders/x",
            "https://maps.google.com/?q=38.7,-9.1",
            "https://drive.google.com/drive/folders/x y",
        ).forEach { assertNull(it, RegrasPlanilha.linkPastaDrive(it)) }
    }

    @Test
    fun pastasRenomeadasGuardamAChaveAntigaENenhumaVaiParaEncomenda() {
        assertEquals("PROJETO EM OBRA", PastasObraDrive.chave(PastasObraDrive.PROJETO))
        assertEquals("DESENHO TECNICO", PastasObraDrive.chave(PastasObraDrive.RASCUNHO))
        assertEquals("ACESSO A OBRA", PastasObraDrive.chave(PastasObraDrive.ACESSO))
        assertEquals("FOTOS DA OBRA", PastasObraDrive.chave(PastasObraDrive.FOTOS))
        assertEquals("PROJETO DE OBRA", PastasObraDrive.deDocumento("project", null))
        assertEquals("EQUIPAMENTOS", PastasObraDrive.deDocumento("", "eq1"))
        assertEquals("FOTOS DA OBRA", PastasObraDrive.deDocumento("", null))
        assertEquals("FOTOS DA OBRA", PastasObraDrive.deDocumento("", " "))
    }
}
