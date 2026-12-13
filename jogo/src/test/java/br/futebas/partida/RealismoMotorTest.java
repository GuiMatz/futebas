package br.futebas.partida;

import br.futebas.ferramentas.CalibrarMotor;
import br.futebas.mundo.Posicao;
import br.futebas.mundo.Rng;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Realismo do motor (11/12/2026, docs/BALANCO-2026-11.md): bola parada com cabeçada e assistência de quem
 * bateu, defensores com uma parte pequena dos gols, características que mudam quem faz o lance, e a
 * expulsão pesando no resultado.
 */
class RealismoMotorTest {
    static final int N = 3000;

    @Test
    void bolaParadaDefensoresEAssistencias() {
        Rng rng = new Rng(21);
        OpcoesPartida op = new OpcoesPartida();
        Map<String, Integer> jogada = new HashMap<>();
        int gols = 0, defensores = 0, assistiveis = 0, assistidos = 0, escanteioComBatedor = 0, escanteio = 0;
        for (int i = 0; i < N; i++) {
            TimePartida a = CalibrarMotor.time("A", 70, rng, 3), b = CalibrarMotor.time("B", 70, rng, 3);
            Map<Integer, Posicao> pos = new HashMap<>();
            for (TimePartida t : new TimePartida[]{a, b}) for (Escalado e : t.titulares) pos.put(e.id, e.natural);
            ResultadoPartida r = MotorPartida.simular(a, b, op, rng);
            for (int[] g : r.gols) {
                assertEquals(6, g.length, "o motor lance a lance guarda a jogada do gol");
                String j = ResultadoPartida.JOGADAS_GOL[g[5]];
                jogada.merge(j, 1, Integer::sum);
                gols++;
                if (g[4] == 1) continue;
                Posicao p = pos.get(g[1]);
                if (p == Posicao.ZAG || p == Posicao.LD || p == Posicao.LE) defensores++;
                if (!j.equals("penalti")) {
                    assistiveis++;
                    if (g[3] != 0) assistidos++;
                }
                if (j.equals("escanteio")) {
                    escanteio++;
                    if (g[3] != 0) escanteioComBatedor++;
                }
                if (j.equals("falta_cabeca")) assertNotEquals(0, g[3], "falta cruzada: a assistência é do batedor");
            }
        }
        double pDef = (double) defensores / gols, pAss = (double) assistidos / assistiveis;
        assertTrue(pDef > 0.07 && pDef < 0.18, "defensores fazem ~10–15% dos gols: " + pDef);
        assertTrue(pAss > 0.65 && pAss < 0.80, "~70–75% dos gols com assistência: " + pAss);
        assertTrue(jogada.getOrDefault("falta_cabeca", 0) > gols * 0.02, "há gol de cabeça em falta cruzada: " + jogada);
        assertTrue(jogada.getOrDefault("fora", 0) > gols * 0.08, "chute de fora é ~12% dos gols: " + jogada);
        assertTrue(jogada.getOrDefault("penalti", 0) < gols * 0.13, "pênalti não domina: " + jogada);
        assertTrue(escanteioComBatedor > escanteio * 0.7, "escanteio: quase sempre com a assistência de quem bateu");
    }

    @Test
    void cabeceioFazOCentroavanteCabecearMais() {
        int[] comTraco = cabecadasDoCentroavante(true), semTraco = cabecadasDoCentroavante(false);
        assertTrue(comTraco[0] > semTraco[0] * 1.3, "com cabeceio, mais gols de cabeça do CA: " + comTraco[0] + " x " + semTraco[0]);
    }

    /** {gols de cabeça do 1º CA de A, gols dele}. */
    static int[] cabecadasDoCentroavante(boolean cabeceio) {
        Rng rng = new Rng(5);
        OpcoesPartida op = new OpcoesPartida();
        int cab = 0, todos = 0;
        for (int i = 0; i < N; i++) {
            TimePartida a = CalibrarMotor.time("A", 70, rng, 0), b = CalibrarMotor.time("B", 70, rng, 0);
            Escalado ca = null;
            for (Escalado e : a.titulares) if (e.vaga == Posicao.CA && ca == null) ca = e;
            if (cabeceio) ca.tracos = Escalado.T_CABECEIO;
            ResultadoPartida r = MotorPartida.simular(a, b, op, rng);
            for (int[] g : r.gols) {
                if (g[1] != ca.id || g[4] == 1) continue;
                todos++;
                String j = ResultadoPartida.JOGADAS_GOL[g[5]];
                if (j.equals("cabeca") || j.equals("escanteio") || j.equals("falta_cabeca")) cab++;
            }
        }
        return new int[]{cab, todos};
    }

    @Test
    void timeComUmExpulsoPerdeMais() {
        Rng rng = new Rng(9);
        OpcoesPartida op = new OpcoesPartida();
        int jogos = 0, derrotas = 0, vitorias = 0;
        for (int i = 0; i < 20000 && jogos < 600; i++) {
            ResultadoPartida r = MotorPartida.simular(CalibrarMotor.time("A", 70, rng, 0), CalibrarMotor.time("B", 70, rng, 0), op, rng);
            if (r.vermelhos.size() != 1) continue;
            int lado = r.vermelhos.get(0)[0];
            int pro = lado == 0 ? r.golsMandante : r.golsVisitante, contra = lado == 0 ? r.golsVisitante : r.golsMandante;
            jogos++;
            if (pro < contra) derrotas++;
            else if (pro > contra) vitorias++;
        }
        assertTrue(jogos > 200, "há expulsões: " + jogos);
        assertTrue(derrotas > vitorias * 1.6, "um a menos pesa: V " + vitorias + " D " + derrotas + " em " + jogos);
    }
}
