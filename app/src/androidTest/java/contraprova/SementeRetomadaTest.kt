package contraprova

import androidx.test.platform.app.InstrumentationRegistry
import contraprova.analise.Etapa
import contraprova.analise.Nota
import contraprova.analise.SessaoAnalise
import contraprova.analise.TipoNota
import contraprova.caso.*
import contraprova.conversa.Autor
import contraprova.conversa.Mensagem
import contraprova.conversa.PersonaCliente
import contraprova.conversa.SessaoConversa
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Prepara a verificação manual de morte de processo. Só roda com `-e semente true` e em instalação descartável:
 * grava dois casos fictícios, uma conversa começada e uma chave de mentira (o app só abre Análise com conta). Não faça perguntas à IA.
 */
class SementeRetomadaTest {
    @Test fun gravarCasosFicticiosEContaDeMentira() =
        runBlocking {
            assumeTrue(InstrumentationRegistry.getArguments().getString("semente") == "true")
            Dependencias.inicializar(InstrumentationRegistry.getInstrumentation().targetContext)
            Dependencias.conta.definirChaveApi("chave-ficticia-sem-valor")
            listOf("aurora" to "Armazém Aurora", "boreal" to "Oficina Boreal").forEachIndexed { i, (id, nome) ->
                Dependencias.arquivoCasos.salvar(
                    Caso(
                        id = id,
                        empresa = Empresa(nome, "$nome Ltda.", "Comércio", "SP", 2010, 5, "Caso totalmente fictício"),
                        nivel = Nivel.INICIANTE,
                        incomum = false,
                        pedido = Pedido("Giro", 1000, 12, "Estoque", 0),
                        dre = Dre("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0),
                        balanco = Balanco("2026", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
                        fluxo = FluxoCaixa("2026", 0, 0, 0),
                        dividas = emptyList(),
                        garantias = emptyList(),
                        documentosFaltantes = emptyList(),
                        fatosOcultos = emptyList(),
                        criadoEm = 2L - i,
                    ),
                )
            }
            Dependencias.arquivoSessoes.salvar(
                SessaoAnalise(
                    "sessao-aurora",
                    "aurora",
                    etapa = Etapa.HIPOTESES,
                    notas = listOf(Nota("nota-aurora", TipoNota.HIPOTESE, "Nota confirmada da Aurora", emptyList(), 1)),
                    criadaEm = 1,
                    atualizadaEm = 1,
                ),
            )
            Dependencias.arquivoConversas.salvar(
                SessaoConversa(
                    id = "conversa-boreal",
                    casoId = "boreal",
                    persona =
                        PersonaCliente("Lia Exemplo", 50, "sócia", "direta", "informal", emptyList(), emptyList(), emptyList(), "pressão"),
                    mensagens =
                        listOf(
                            Mensagem("g1", Autor.GERENTE, "Como está o caixa?", 1),
                            Mensagem("c1", Autor.CLIENTE, "Apertado, mas em dia.", 2),
                        ),
                    criadaEm = 1,
                    atualizadaEm = 2,
                ),
            )
        }
}
