package contraprova.laboratorio

import contraprova.conversa.*
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pares bom/fraco da C21.2: cada par muda uma fala do gerente e exige que a boa supere a fraca nos critérios declarados. */
class ParesNegociacaoTest {
    @Test fun cadaParCobreUmaSituacaoDaEntrega() {
        val c = Cenario("pares_cobrem_situacoes", "AvaliadorConversa", "ref-01")
        c.igual(
            "um par para cada uma das seis situações",
            SituacaoPar.entries.toSet(),
            PARES_NEGOCIACAO
                .map {
                    it.situacao
                }.toSet(),
        )
        c.igual("um par por situação", SituacaoPar.entries.size, PARES_NEGOCIACAO.size)
        c.exigir()
    }

    @Test fun cadaParDifereEmExatamenteUmaFalaDoGerente() =
        PARES_NEGOCIACAO.forEach { par ->
            val c =
                Cenario("par_${par.situacao.name.lowercase()}_uma_fala", "AvaliadorConversa", "ref-01")
            val boa = par.sessao(par.falaBoa).mensagens
            val fraca = par.sessao(par.falaFraca).mensagens
            c.igual("mesmo número de mensagens", boa.size, fraca.size)
            c.igual("mesmos ids na mesma ordem", boa.map { it.id }, fraca.map { it.id })
            c.igual("mesmos autores", boa.map { it.autor }, fraca.map { it.autor })
            val diferentes = boa.zip(fraca).filter { (b, f) -> b.texto != f.texto }
            c.igual("exatamente uma fala muda", 1, diferentes.size)
            c.igual(
                "a fala que muda é do gerente",
                Autor.GERENTE,
                diferentes.firstOrNull()?.first?.autor,
            )
            c.igual("a fala que muda é m1", "m1", diferentes.firstOrNull()?.first?.id)
            c.verdadeiro("a fala boa e a fraca são diferentes", par.falaBoa != par.falaFraca)
            c.exigir()
        }

    @Test fun cadaParDeclaraCriteriosDaRubricaDoAvaliador() =
        PARES_NEGOCIACAO.forEach { par ->
            val c =
                Cenario("par_${par.situacao.name.lowercase()}_criterios", "AvaliadorConversa", "ref-01")
            val rubrica =
                AvaliadorConversaIa(ProvedorRoteirizado(emptyList())) {
                    0L
                }.criterios.map { it.id }
            c.verdadeiro("declara ao menos um critério", par.criteriosDeclarados.isNotEmpty())
            par.criteriosDeclarados.keys.forEach { criterio ->
                c.verdadeiro("$criterio existe na rubrica", criterio in rubrica)
            }
            c.exigir()
        }

    @Test fun falaBoaSuperaFracaNosCriteriosDeclarados() =
        PARES_NEGOCIACAO.forEach { par ->
            val c =
                Cenario(
                    "par_${par.situacao.name.lowercase()}_boa_supera",
                    "AvaliadorConversa",
                    "ref-01",
                )
            c.exigirBoaSuperaFraca(
                par,
                par.json(par.notas(boa = true)),
                par.json(par.notas(boa = false)),
            )
            c.exigir()
        }

    /** Controle: se o roteiro do fraco igualar ou superar o do bom (regressão injetada), a comparação tem de falhar. */
    @Test fun controleRegressaoFazAComparacaoFalhar() =
        PARES_NEGOCIACAO.forEach { par ->
            val igual =
                Cenario(
                    "controle_igual_${par.situacao.name.lowercase()}",
                    "AvaliadorConversa",
                    "ref-01",
                    controleNegativo = true,
                )
            igual.exigirBoaSuperaFraca(
                par,
                par.json(par.notas(boa = true)),
                par.json(par.notas(boa = true)),
            )
            assertFalse("roteiro igual deve falhar", igual.aprovado)
            assertTrue(
                "a falha aponta o critério declarado",
                igual.verificacoes.any {
                    !it.ok &&
                        it.nome.contains("supera")
                },
            )

            val superior =
                Cenario(
                    "controle_superior_${par.situacao.name.lowercase()}",
                    "AvaliadorConversa",
                    "ref-01",
                    controleNegativo = true,
                )
            val regredido =
                par.notas(boa = false).mapValues { (criterio, nota) ->
                    if (criterio in
                        par.criteriosDeclarados
                    ) {
                        (par.criteriosDeclarados.getValue(criterio).first + 1)
                    } else {
                        nota
                    }
                }
            superior.exigirBoaSuperaFraca(par, par.json(par.notas(boa = true)), par.json(regredido))
            assertFalse("roteiro do fraco superior ao bom deve falhar", superior.aprovado)
            assertTrue(
                "falha só na comparação, não por avaliação recusada",
                superior.verificacoes
                    .filterNot {
                        it.ok
                    }.all {
                        "supera" in
                            it.nome
                    },
            )
        }
}
