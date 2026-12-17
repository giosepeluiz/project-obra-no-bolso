package de.arqueirover.obranobolso.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.MessageDigest

class AtualizadorAppTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun soBaixaDeReleaseOficial() {
        val base = "https://github.com/giosepeluiz/project-obra-no-bolso/releases/download/v1.0.0/a.apk"
        assertTrue(AtualizadorApp.urlDeReleaseOficial(base))
        listOf(
            "http://github.com/giosepeluiz/project-obra-no-bolso/releases/download/v1/a.apk",
            "https://github.com.evil.com/giosepeluiz/project-obra-no-bolso/releases/download/v1/a.apk",
            "https://github.com@evil.com/giosepeluiz/project-obra-no-bolso/releases/download/v1/a.apk",
            "https://github.com/outro/repo/releases/download/v1/a.apk",
            "https://github.com:8443/giosepeluiz/project-obra-no-bolso/releases/download/v1/a.apk",
            "file:///sdcard/a.apk", "",
        ).forEach { assertFalse(it, AtualizadorApp.urlDeReleaseOficial(it)) }
    }

    @Test
    fun bloqueiaDowngradeEComparaSemver() {
        assertTrue(AtualizadorApp.ehVersaoMaisNova("0.10.0", "0.10.1"))
        assertTrue(AtualizadorApp.ehVersaoMaisNova("0.10.0", "0.11.0"))
        assertFalse(AtualizadorApp.ehVersaoMaisNova("0.10.0", "0.10.0"))
        assertFalse(AtualizadorApp.ehVersaoMaisNova("0.10.0", "0.9.9"))
    }

    @Test(expected = IllegalStateException::class)
    fun recusaDraftNoJsonDeRelease() {
        AtualizadorApp.interpretarReleaseGithub("""{"tag_name":"v0.11.0","draft":true,"prerelease":false}""")
    }

    @Test
    fun interpretaReleaseESelecionaApkEChecksum() {
        val json = """
            {
              "tag_name": "v0.11.0",
              "draft": false,
              "prerelease": false,
              "body": "Dados móveis corrigidos",
              "html_url": "https://github.com/giosepeluiz/project-obra-no-bolso/releases/tag/v0.11.0",
              "assets": [
                {"name": "ObraNoBolso-0.11.0-Android.apk", "browser_download_url": "https://github.com/a/app.apk"},
                {"name": "checksums.sha256", "browser_download_url": "https://github.com/a/checksums.sha256"},
                {"name": "inseguro.apk", "browser_download_url": "http://http.local/bad.apk"}
              ]
            }
        """.trimIndent()
        val rel = AtualizadorApp.interpretarReleaseGithub(json)
        assertEquals("0.11.0", rel.versao)
        assertEquals(2, rel.assets.size)
        val apk = AtualizadorApp.selecionarAssetApk(rel.assets)
        assertNotNull(apk)
        assertEquals("ObraNoBolso-0.11.0-Android.apk", apk?.nome)

        val hashEsperado = "b".repeat(64)
        val txt = "$hashEsperado  *./ObraNoBolso-0.11.0-Android.apk\n"
        assertEquals(hashEsperado, AtualizadorApp.extrairSha256(txt, apk!!.nome))
        assertNull(AtualizadorApp.extrairSha256(txt, "outro.apk"))
    }

    @Test
    fun calculaSha256DeArquivoCorretamente() {
        val arq = tmp.newFile("teste.apk").apply { writeBytes("apk-conteudo".toByteArray()) }
        val esperado = MessageDigest.getInstance("SHA-256")
            .digest("apk-conteudo".toByteArray())
            .joinToString("") { "%02x".format(it) }
        assertEquals(esperado, AtualizadorApp.calcularSha256Hex(arq))
    }
}
