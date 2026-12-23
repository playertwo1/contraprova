package contraprova.dados

import org.junit.Assert.*
import org.junit.Test

class CifraBackupTest {
    private val segredo = "diário fictício: refinanciar a padaria"

    @Test fun cifraIdaEVolta() {
        val envelope = cifrarBackup(segredo, "senha-ficticia-1")
        assertTrue(ehBackupCifrado(envelope))
        assertEquals(segredo, decifrarBackup(envelope, "senha-ficticia-1"))
    }

    @Test fun senhaErradaFalhaSemDevolverTexto() {
        val envelope = cifrarBackup(segredo, "senha-ficticia-1")
        try {
            decifrarBackup(envelope, "outra-senha-2")
            fail("deveria falhar")
        } catch (
            e: SenhaBackupInvalida,
        ) {
            assertFalse(e.message!!.contains("diário"))
        }
    }

    @Test fun envelopeNaoContemTextoClaro() {
        val envelope = cifrarBackup(segredo, "senha-ficticia-1")
        assertFalse(envelope.contains("diário"))
        assertFalse(envelope.contains("padaria"))
        assertFalse(envelope.contains("senha-ficticia-1"))
    }

    @Test fun envelopeAlteradoEhRecusado() {
        val envelope = cifrarBackup(segredo, "senha-ficticia-1")
        val dados = Regex("\"dados\": \"([^\"]+)\"").find(envelope)!!.groupValues[1]
        val adulterado =
            envelope.replace(
                dados,
                (
                    if (dados[0] ==
                        'A'
                    ) {
                        "B"
                    } else {
                        "A"
                    }
                ) + dados.drop(1),
            )
        try {
            decifrarBackup(adulterado, "senha-ficticia-1")
            fail("deveria falhar")
        } catch (
            _: SenhaBackupInvalida,
        ) {
        }
    }

    @Test fun cadaCifraUsaSalEIvNovos() {
        assertNotEquals(
            cifrarBackup(segredo, "senha-ficticia-1"),
            cifrarBackup(segredo, "senha-ficticia-1"),
        )
    }

    @Test fun senhaCurtaEhRecusada() {
        try {
            cifrarBackup(segredo, "curta")
            fail("deveria recusar")
        } catch (
            _: IllegalArgumentException,
        ) {
        }
    }

    @Test fun backupCompletoCifradoIdaEVolta() {
        val dados =
            DadosBackup(
                casos = listOf(casoFicticio("c1")),
                diario = listOf(diarioFicticio("d1", texto = segredo)),
            )
        val arquivo = exportarBackup(dados, "senha-ficticia-1")
        assertFalse(arquivo.contains(segredo))
        assertEquals(dados, lerBackup(decifrarBackup(arquivo, "senha-ficticia-1")))
        assertTrue(exportarBackup(dados).contains(segredo))
    }

    @Test fun backupPuroNaoEhConfundidoComCifrado() {
        assertFalse(ehBackupCifrado(montarBackup(DadosBackup())))
        assertFalse(ehBackupCifrado("não é json"))
    }

    @Test fun registroDeFalhaNaoVazaMensagem() {
        val linhas = mutableListOf<String>()
        val anterior = RegistroFalhas.escritor
        RegistroFalhas.escritor = { linhas += it }
        try {
            RegistroFalhas.registrar(
                "importar backup",
                IllegalStateException("texto sensível do diário"),
            )
        } finally {
            RegistroFalhas.escritor =
                anterior
        }
        assertEquals(listOf("importar backup falhou: IllegalStateException"), linhas)
    }
}
