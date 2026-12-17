package de.arqueirover.obranobolso.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleDrivePickerTest {
    @Test
    fun interpretarPayloadSelecao_rejeitaStateDivergente() {
        val res = GoogleDrivePicker.interpretarPayloadSelecao(
            """{"id":"abc","name":"AGENDA","state":"errado"}""",
            stateEsperado = "certo",
        )
        assertEquals(RetornoLoopbackPicker.Erro, res)
    }

    @Test
    fun interpretarPayloadSelecao_aceitaPlanilhaSelecionadaECancelamento() {
        val ok = GoogleDrivePicker.interpretarPayloadSelecao(
            """{"id":"123","name":"RECTIFICAÇÃO 2027","state":"st-1"}""",
            stateEsperado = "st-1",
        )
        assertTrue(ok is RetornoLoopbackPicker.Selecionada)
        val sel = (ok as RetornoLoopbackPicker.Selecionada).planilha
        assertEquals("123", sel.id)
        assertEquals("RECTIFICAÇÃO 2027", sel.nome)

        val cancel = GoogleDrivePicker.interpretarPayloadSelecao(
            """{"cancelado":true,"state":"st-1"}""",
            stateEsperado = "st-1",
        )
        assertEquals(RetornoLoopbackPicker.Cancelada, cancel)
    }

    @Test
    fun htmlPickerIncluiMeuDriveECompartilhados() {
        val html = GoogleDrivePicker.construirHtmlPicker(
            accessToken = "tok",
            apiKey = "key",
            appId = "999",
            state = "st-1",
            origem = "http://127.0.0.1:4321",
        )
        assertTrue(html.contains("SUPPORT_DRIVES"))
        assertTrue(html.contains("SIMPLE_UPLOAD_DISABLED"))
        assertTrue(html.contains("application/vnd.google-apps.spreadsheet"))
        assertTrue(html.contains("setOwnedByMe(false)"))
        assertTrue(html.contains("setIncludeFolders(false)"))
        assertFalse(html.contains("https://www.googleapis.com/auth/drive\""))
    }
}
