package contraprova.diagnostico

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TesteIaValidacaoTest {
    @Test
    fun aceitaSomenteEmpresaESetorComoTextosNaoVazios() {
        assertEquals("Aurora", extrairEmpresaValida("""{"empresa":"Aurora","setor":"Comércio"}"""))
        assertNull(extrairEmpresaValida("""{"empresa":42,"setor":"Comércio"}"""))
        assertNull(extrairEmpresaValida("""{"empresa":"Aurora"}"""))
        assertNull(extrairEmpresaValida("""{"empresa":"Aurora","setor":123}"""))
        assertNull(extrairEmpresaValida("""{"empresa":"Aurora","setor":"   "}"""))
        assertNull(extrairEmpresaValida("""{"setor":"Comércio"}"""))
    }
}
