import io
import json
import sys
import tempfile
import unittest
from contextlib import redirect_stderr, redirect_stdout
from datetime import datetime, timezone
from pathlib import Path

SCRIPTS_DIR = Path(__file__).resolve().parent
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import analisar_registro as ar  # noqa: E402


def _ms(ano: int, mes: int, dia: int, hora: int = 12, minuto: int = 0) -> int:
    return int(datetime(ano, mes, dia, hora, minuto, tzinfo=timezone.utc).timestamp() * 1000)


def _pacote_base(gerado_em: int, **extras) -> dict:
    dados = {
        "formato": "contraprova-registro",
        "versao": 1,
        "geradoEm": gerado_em,
        "aparelho": {"versaoApp": "0.5.0", "build": 12, "android": 34, "modelo": "Pixel Teste"},
        "provedores": {},
        "modelos": {},
        "esforcos": {},
        "calibracao": [],
        "eventos": [],
        "conversas": [],
        "analises": [],
        "casos": [],
    }
    dados.update(extras)
    return dados


class TestAnalisarRegistro(unittest.TestCase):
    def test_campos_padrao_omitidos(self):
        # Simula JSON gerado pelo kotlinx.serialization com valores padrão omitidos
        # (sem detalhes em evento, sem comentario/versaoAvaliador/modeloAvaliador em NotaAutor,
        # sem origem em SessaoConversa, sem tolerancia/iaAcima/iaAbaixo/dentroDaTolerancia em ResumoCriterio).
        pacote = _pacote_base(
            _ms(2026, 12, 10),
            calibracao=[
                {
                    "regua": "Análise",
                    "sessoes": 1,
                    "dias": 1,
                    "criterios": [
                        {
                            "nome": "Capacidade de pagamento",
                            "maximo": 30,
                            "sessoes": 1,
                            "erroMedio": 2.0,
                            "erroNormalizado": 0.066,
                            "sempreNoMesmoSentido": False,
                        }
                    ],
                }
            ],
            eventos=[
                {"quando": _ms(2026, 12, 10, 9), "tipo": "APP_ABERTO"},
                {
                    "quando": _ms(2026, 12, 10, 10),
                    "tipo": "CHAMADA_IA",
                    "detalhes": {"papel": "AVALIADOR", "modelo": "gemini-teste", "desfecho": "OK", "ms": "1500"},
                    "campoInesperado": "ignorar",
                },
            ],
            analises=[
                {
                    "id": "a-1",
                    "casoId": "c-1",
                    "criadaEm": _ms(2026, 12, 10, 9),
                    "atualizadaEm": _ms(2026, 12, 10, 10),
                    "avaliacao": {
                        "criterios": [
                            {
                                "criterio": "CAPACIDADE_PAGAMENTO",
                                "pontos": 22,
                                "evidencia": "ev",
                                "comentario": "ok",
                            }
                        ],
                        "total": 22,
                        "observado": [],
                        "inferencia": [],
                        "desconhecido": [],
                        "desfechosAlternativos": [],
                        "avaliadaEm": _ms(2026, 12, 10, 10),
                    },
                    "calibracao": {
                        "notas": {"CAPACIDADE_PAGAMENTO": 20},
                        "criadaEm": _ms(2026, 12, 10, 9, 30),
                    },
                    "opiniaoIa": {
                        "notas": {"avaliacao_justa": 4},
                        "criadaEm": _ms(2026, 12, 10, 10, 5),
                    },
                }
            ],
            conversas=[
                {
                    "id": "conv-1",
                    "criadaEm": _ms(2026, 12, 10, 11),
                    "atualizadaEm": _ms(2026, 12, 10, 12),
                }
            ],
        )
        relatorio = ar.gerar_relatorio(ar.mesclar_pacotes([("p1.json", pacote)]))
        self.assertIn("## 1. Resumo", relatorio)
        self.assertIn("| Capacidade de pagamento | 1 | 2,00 | 3 | 0 | 0 | fora |", relatorio)
        self.assertIn("| A avaliação foi justa? | 1 | 4,00 |", relatorio)
        self.assertIn("| AVALIADOR | gemini-teste | 1 | 0 | 1,50 | 1,50 |", relatorio)
        self.assertIn("Conversas com nota do autor: 0/5", relatorio)
        self.assertIn("Análises com nota do autor: 1/5", relatorio)

    def test_dois_arquivos_com_duplicata_e_secao2_mais_recente(self):
        antigo = _pacote_base(
            _ms(2026, 12, 10),
            calibracao=[
                {
                    "regua": "ReguaAntiga",
                    "versaoAvaliador": "v1",
                    "modeloAvaliador": "m1",
                    "sessoes": 1,
                    "dias": 1,
                    "criterios": [
                        {
                            "nome": "Clareza",
                            "maximo": 15,
                            "tolerancia": 1,
                            "sessoes": 1,
                            "erroMedio": 1.0,
                            "erroNormalizado": 0.06,
                            "iaAcima": 1,
                            "iaAbaixo": 0,
                            "dentroDaTolerancia": True,
                            "sempreNoMesmoSentido": False,
                        }
                    ],
                }
            ],
            eventos=[
                {
                    "quando": _ms(2026, 12, 10, 10),
                    "tipo": "ANOTACAO",
                    "detalhes": {"onde": "Replay", "texto": "Mesma anotação"},
                }
            ],
            conversas=[
                {
                    "id": "conv-dup",
                    "criadaEm": _ms(2026, 12, 10, 9),
                    "atualizadaEm": _ms(2026, 12, 10, 9),
                    "calibracao": {"notas": {"clareza": 10}, "criadaEm": _ms(2026, 12, 10, 9)},
                }
            ],
        )
        recente = _pacote_base(
            _ms(2026, 12, 12),
            calibracao=[
                {
                    "regua": "ReguaNova",
                    "versaoAvaliador": "v2",
                    "modeloAvaliador": "m2",
                    "sessoes": 2,
                    "dias": 2,
                    "criterios": [
                        {
                            "nome": "Escuta ativa",
                            "maximo": 20,
                            "tolerancia": 2,
                            "sessoes": 2,
                            "erroMedio": 1.5,
                            "erroNormalizado": 0.075,
                            "iaAcima": 1,
                            "iaAbaixo": 1,
                            "dentroDaTolerancia": True,
                            "sempreNoMesmoSentido": False,
                        }
                    ],
                }
            ],
            eventos=[
                {
                    "quando": _ms(2026, 12, 10, 10),
                    "tipo": "ANOTACAO",
                    "detalhes": {"onde": "Replay", "texto": "Mesma anotação"},
                },
                {
                    "quando": _ms(2026, 12, 11, 10),
                    "tipo": "ANOTACAO",
                    "detalhes": {"onde": "Análise", "texto": "Segunda anotação"},
                },
            ],
            conversas=[
                {
                    "id": "conv-dup",
                    "criadaEm": _ms(2026, 12, 10, 9),
                    "atualizadaEm": _ms(2026, 12, 11, 15),
                    "calibracao": {
                        "notas": {"clareza": 12},
                        "comentario": "Versão atualizada",
                        "criadaEm": _ms(2026, 12, 11, 15),
                    },
                    "avaliacao": {
                        "criterios": [
                            {"criterioId": "clareza", "nota": 15, "justificativa": "", "mensagens": []}
                        ],
                        "total": 15,
                        "resumo": "",
                        "comentarios": [],
                        "avaliadaEm": _ms(2026, 12, 11, 15),
                    },
                }
            ],
        )

        relatorio = ar.gerar_relatorio(
            ar.mesclar_pacotes([("antigo.json", antigo), ("recente.json", recente)])
        )
        self.assertIn("recente.json", relatorio)
        self.assertIn("ReguaNova", relatorio)
        self.assertNotIn("ReguaAntiga", relatorio)
        self.assertIn("Conversas: 1 (1 com nota do autor", relatorio)
        self.assertEqual(relatorio.count("Mesma anotação"), 1)
        self.assertIn("Segunda anotação", relatorio)
        self.assertIn("Versão atualizada", relatorio)

    def test_arquivo_invalido_sai_com_codigo_2_sem_traceback(self):
        with tempfile.TemporaryDirectory() as tmp:
            nao_json = Path(tmp) / "lixo.json"
            nao_json.write_text("{nao eh json", encoding="utf-8")
            stderr = io.StringIO()
            with redirect_stderr(stderr):
                codigo = ar.main([str(nao_json)])
            self.assertEqual(codigo, 2)
            self.assertNotIn("Traceback", stderr.getvalue())
            self.assertTrue(stderr.getvalue().strip())

            outro_formato = Path(tmp) / "outro.json"
            outro_formato.write_text(json.dumps({"formato": "outro"}), encoding="utf-8")
            stderr = io.StringIO()
            with redirect_stderr(stderr):
                codigo = ar.main([str(outro_formato)])
            self.assertEqual(codigo, 2)
            self.assertNotIn("Traceback", stderr.getvalue())
            self.assertIn("contraprova-registro", stderr.getvalue())

    def test_relatorio_vazio(self):
        pacote = _pacote_base(_ms(2026, 12, 10))
        relatorio = ar.gerar_relatorio(ar.mesclar_pacotes([("vazio.json", pacote)]))
        # Seções 2 a 7 devem mostrar "Sem dados."
        self.assertEqual(relatorio.count("Sem dados."), 6)
        self.assertIn("em andamento", relatorio)

    def test_p95_e_mediana(self):
        eventos = [
            {
                "quando": _ms(2026, 12, 10, 10, i),
                "tipo": "CHAMADA_IA",
                "detalhes": {
                    "papel": "CLIENTE",
                    "modelo": "modelo-x",
                    "ms": str(i * 1000),
                    "desfecho": "OK" if i <= 18 else "TEMPO_ESGOTADO",
                },
            }
            for i in range(1, 21)
        ]
        pacote = _pacote_base(_ms(2026, 12, 10), eventos=eventos)
        relatorio = ar.gerar_relatorio(ar.mesclar_pacotes([("perf.json", pacote)]))
        self.assertIn("| CLIENTE | modelo-x | 20 | TEMPO_ESGOTADO: 2 | 9,50 | 18,00 |", relatorio)

    def test_sinal_da_diferenca(self):
        pacote = _pacote_base(
            _ms(2026, 12, 10),
            analises=[
                {
                    "id": "a-sinal",
                    "casoId": "c-1",
                    "criadaEm": _ms(2026, 12, 10),
                    "atualizadaEm": _ms(2026, 12, 10),
                    "calibracao": {
                        "notas": {"CAPACIDADE_PAGAMENTO": 18, "RISCO": 16},
                        "comentario": "conferir sinal",
                        "criadaEm": _ms(2026, 12, 10),
                    },
                    "avaliacao": {
                        "criterios": [
                            {"criterio": "CAPACIDADE_PAGAMENTO", "pontos": 24, "evidencia": "", "comentario": ""},
                            {"criterio": "RISCO", "pontos": 11, "evidencia": "", "comentario": ""},
                        ],
                        "total": 35,
                        "observado": [],
                        "inferencia": [],
                        "desconhecido": [],
                        "desfechosAlternativos": [],
                        "avaliadaEm": _ms(2026, 12, 10),
                    },
                }
            ],
        )
        relatorio = ar.gerar_relatorio(ar.mesclar_pacotes([("sinal.json", pacote)]))
        # IA (24) - autor (18) = +6
        self.assertIn("| a-sinal | Capacidade de pagamento | 18 | 24 | +6 | conferir sinal |", relatorio)
        # IA (11) - autor (16) = -5
        self.assertIn("| a-sinal | Risco e mitigação | 16 | 11 | -5 | conferir sinal |", relatorio)

    def test_empates_nao_entram_em_maiores_divergencias(self):
        pacote = _pacote_base(
            _ms(2026, 12, 10),
            analises=[
                {
                    "id": "a-empate",
                    "casoId": "c-1",
                    "criadaEm": _ms(2026, 12, 10),
                    "atualizadaEm": _ms(2026, 12, 10),
                    "calibracao": {
                        "notas": {"CAPACIDADE_PAGAMENTO": 20, "RISCO": 15},
                        "criadaEm": _ms(2026, 12, 10),
                    },
                    "avaliacao": {
                        "criterios": [
                            {"criterio": "CAPACIDADE_PAGAMENTO", "pontos": 20, "evidencia": "", "comentario": ""},
                            {"criterio": "RISCO", "pontos": 15, "evidencia": "", "comentario": ""},
                        ],
                        "total": 35,
                        "observado": [],
                        "inferencia": [],
                        "desconhecido": [],
                        "desfechosAlternativos": [],
                        "avaliadaEm": _ms(2026, 12, 10),
                    },
                }
            ],
        )
        relatorio = ar.gerar_relatorio(ar.mesclar_pacotes([("empate.json", pacote)]))
        self.assertIn("Nenhuma divergência (todas as notas coincidiram).", relatorio)
        self.assertNotIn("| a-empate |", relatorio)

    def test_cli_saida_em_arquivo(self):
        with tempfile.TemporaryDirectory() as tmp:
            entrada = Path(tmp) / "reg.json"
            saida = Path(tmp) / "relatorio.md"
            entrada.write_text(json.dumps(_pacote_base(_ms(2026, 12, 10))), encoding="utf-8")
            stdout = io.StringIO()
            with redirect_stdout(stdout):
                codigo = ar.main([str(entrada), "--saida", str(saida)])
            self.assertEqual(codigo, 0)
            self.assertTrue(saida.exists())
            conteudo = saida.read_text(encoding="utf-8")
            self.assertIn("## 8. Progresso do CP6", conteudo)


if __name__ == "__main__":
    unittest.main()
