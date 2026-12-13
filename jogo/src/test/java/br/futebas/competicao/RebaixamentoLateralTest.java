package br.futebas.competicao;

import br.futebas.dados.BancoMundo;
import br.futebas.ferramentas.LongRun;
import br.futebas.ferramentas.MedirRebaixamento;
import com.google.gson.Gson;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pedido do dono (20/11/2026): "o quadrangular do rebaixamento não está funcionando". A fase de
 * rebaixamento vinha depois da final e recebia o campeão (1 clube): ninguém jogava e caíam os piores da
 * classificação geral. Agora ela é uma fase lateral: os eliminados da 1ª fase jogam em paralelo ao
 * mata-mata e os últimos dela caem. Também: grupos por faixa (hexagonal do título / do rebaixamento).
 */
class RebaixamentoLateralTest {

    /** Gauchão 2026 (formato do banco, só os campos que o motor usa). */
    static final String EST_RS = "{\"participantes\":12,\"rebaixados\":2,\"desempates\":[\"pontos\",\"vitorias\",\"saldo\",\"gols_pro\",\"sorteio\"],\"fases\":["
            + "{\"nome\":\"Primeira fase\",\"tipo\":\"especial\",\"observacoes\":\"2 grupos de 6 (antes 3 de 4); cada clube enfrenta só os do outro grupo (6 jogos). "
            + "4 melhores de cada grupo à fase final; 5º e 6º de cada grupo ao quadrangular do rebaixamento.\","
            + "\"fallback\":{\"tipo\":\"grupos\",\"grupos\":2,\"turnos\":1,\"classificam\":4}},"
            + "{\"nome\":\"Quartas de final\",\"tipo\":\"mata_mata\",\"ida_volta\":false,\"desempate\":\"penaltis\",\"chaveamento\":\"1x8\"},"
            + "{\"nome\":\"Semifinais\",\"tipo\":\"mata_mata\",\"ida_volta\":true,\"desempate\":\"penaltis\"},"
            + "{\"nome\":\"Final\",\"tipo\":\"mata_mata\",\"ida_volta\":true,\"desempate\":\"penaltis\"},"
            + "{\"nome\":\"Quadrangular do rebaixamento\",\"tipo\":\"especial\",\"observacoes\":\"4 clubes; 2 rebaixados à Série A2 2027.\","
            + "\"fallback\":{\"tipo\":\"pontos_corridos\",\"turnos\":1}}]}";

    /** Maranhense 2026: o último cai direto, 6º x 7º na Decisão do Descenso (mata-mata), o perdedor cai. */
    static final String EST_MA = "{\"participantes\":8,\"rebaixados\":2,\"fases\":["
            + "{\"nome\":\"Primeira fase\",\"tipo\":\"pontos_corridos\",\"turnos\":1,\"classificam\":4,\"observacoes\":\"Turno único; último cai direto; 6º e 7º jogam a Decisão do Descenso.\"},"
            + "{\"nome\":\"Semifinais\",\"tipo\":\"mata_mata\"},{\"nome\":\"Final\",\"tipo\":\"mata_mata\"},"
            + "{\"nome\":\"Decisão do Descenso\",\"tipo\":\"especial\",\"observacoes\":\"6º x 7º em ida e volta; perdedor cai.\","
            + "\"fallback\":{\"tipo\":\"mata_mata\",\"ida_volta\":true,\"gol_fora\":false,\"desempate\":\"penaltis\"}}]}";

    /** LigaPro Serie A 2026: hexagonal do título (1º–6º), quadrangular (7º–10º) e hexagonal do rebaixamento (11º–16º). */
    static final String ECU_1 = "{\"participantes\":16,\"rebaixados\":2,\"fases\":["
            + "{\"nome\":\"Primeira fase\",\"tipo\":\"pontos_corridos\",\"turnos\":2},"
            + "{\"nome\":\"Segunda fase (hexagonal do título, grupo Sul-Americana e hexagonal do rebaixamento)\",\"tipo\":\"especial\","
            + "\"observacoes\":\"Pontos da 1ª fase são mantidos. 1º–6º: hexagonal ida/volta que define campeão; 7º–10º: quadrangular (Grupo Sul-Americana); "
            + "11º–16º: hexagonal ida/volta, os 2 últimos caem para a Serie B.\",\"fallback\":{\"tipo\":\"grupos\",\"grupos\":3,\"turnos\":2,\"classificam\":0}}]}";

    /** Série C 2026: sem fase lateral, os 2 últimos da 1ª fase caem (já funcionava). */
    static final String BRA_3 = "{\"participantes\":20,\"rebaixados\":2,\"promovidos\":4,\"fases\":["
            + "{\"nome\":\"Primeira fase\",\"tipo\":\"pontos_corridos\",\"turnos\":1,\"classificam\":8,\"observacoes\":\"Turno único, 19 rodadas; 8 melhores avançam, 2 últimos caem.\"},"
            + "{\"nome\":\"Segunda fase\",\"tipo\":\"quadrangular\",\"grupos\":2,\"turnos\":2,\"classificam\":2},"
            + "{\"nome\":\"Final\",\"tipo\":\"mata_mata\",\"ida_volta\":true,\"desempate\":\"penaltis\"}]}";

    static Torneio estadual(String json, int n) {
        Torneio t = new Torneio();
        t.id = "teste";
        t.nome = "Teste";
        t.ambito = "estadual";
        t.ano = 2026;
        t.semente = 77;
        t.formato = new Gson().fromJson(json, br.futebas.dados.Formato.class);
        for (int i = 0; i < n; i++) t.participantes.add("c" + (i < 10 ? "0" : "") + i);
        t.semanaInicio = 10;
        t.semanaFim = 40;
        t.planejar();
        return t;
    }

    static List<String> ultimos(List<String> l, int k) {
        return new ArrayList<>(l.subList(l.size() - k, l.size()));
    }

    @Test
    void gauchaoQuadrangularDoRebaixamentoEmParalelo() {
        for (long semente = 1; semente <= 6; semente++) {
            Torneio t = estadual(EST_RS, 12);
            t.semente = semente;
            t.fases.clear();
            t.partidas.clear();
            t.planejar();
            FaseExec quad = t.fases.get(4), primeira = t.fases.get(0);
            assertTrue(quad.lateral, "quadrangular é fase lateral");
            assertEquals(0, quad.origem);
            assertEquals(4, quad.entrantes);
            assertEquals(5, quad.origemDe);
            assertEquals(6, quad.origemAte);
            // não alonga o estadual: o quadrangular (3 datas) cabe nas datas do mata-mata (quartas 1 + semis 2 + final 2)
            assertEquals(primeira.numDatas + 5, t.totalDatas);
            assertEquals(primeira.dataInicial + primeira.numDatas, quad.dataInicial);
            t.concluir(new FormatosTest.Falso());
            assertTrue(t.encerrado && quad.concluida);
            // os 5º e 6º de cada grupo
            Set<String> esperados = new HashSet<>();
            for (int g = 0; g < 2; g++) {
                List<LinhaTabela> tab = t.tabela(0, g);
                esperados.add(tab.get(4).clubeId);
                esperados.add(tab.get(5).clubeId);
            }
            assertEquals(esperados, new HashSet<>(quad.clubes));
            List<LinhaTabela> tq = t.tabela(4, 0);
            for (LinhaTabela l : tq) assertEquals(3, l.jogos, "turno único entre os 4");
            // caem os 2 últimos do quadrangular
            assertEquals(List.of(tq.get(2).clubeId, tq.get(3).clubeId), ultimos(t.classificacao, 2));
            // o título segue o mata-mata: campeão = vencedor da final, que não jogou o quadrangular
            FaseExec fin = t.fases.get(3);
            assertEquals(fin.vivos.get(0), t.campeao);
            assertFalse(quad.clubes.contains(t.campeao));
            // os 8 do mata-mata ficam à frente dos 4 do quadrangular
            for (int i = 0; i < 8; i++) assertFalse(quad.clubes.contains(t.classificacao.get(i)));
            assertEquals(12, new HashSet<>(t.classificacao).size());
            // jogos do quadrangular nas mesmas datas do mata-mata, sem clube com dois jogos na mesma data
            boolean juntos = false;
            for (Partida p : t.partidas) {
                if (p.fase != 4) continue;
                for (Partida q : t.partidas) if (q.data == p.data && t.fases.get(q.fase).mataMata()) juntos = true;
            }
            assertTrue(juntos, "o quadrangular divide datas com o mata-mata");
            for (int d = 0; d < t.totalDatas; d++) {
                Set<String> viu = new HashSet<>();
                for (Partida p : t.partidas) if (p.data == d) {
                    assertTrue(viu.add(p.mandante), "dois jogos na data " + d);
                    assertTrue(viu.add(p.visitante), "dois jogos na data " + d);
                }
            }
        }
    }

    @Test
    void saveNoMeioDoQuadrangularContinua() {
        Torneio t = estadual(EST_RS, 12);
        FormatosTest.Falso ex = new FormatosTest.Falso();
        int meio = t.fases.get(4).dataInicial + 1;
        while (t.proximaData <= meio) t.jogarProximaData(ex);
        assertTrue(t.fases.get(4).iniciada && !t.fases.get(4).concluida);
        Torneio volta = new Gson().fromJson(new Gson().toJson(t), Torneio.class);
        volta.reconstruir();
        volta.concluir(ex);
        assertTrue(volta.encerrado);
        List<LinhaTabela> tq = volta.tabela(4, 0);
        assertEquals(List.of(tq.get(2).clubeId, tq.get(3).clubeId), ultimos(volta.classificacao, 2));
        // save antigo (sem os campos novos): a fase vem como fase comum
        FaseExec velha = new Gson().fromJson("{\"indice\":4,\"nome\":\"Quadrangular\",\"tipo\":\"pontos_corridos\"}", FaseExec.class);
        assertFalse(velha.lateral);
        assertEquals(-1, velha.origem);
        assertFalse(velha.faixas);
    }

    @Test
    void maranhenseDecisaoDoDescensoEUltimoDireto() {
        Torneio t = estadual(EST_MA, 8);
        FaseExec dec = t.fases.get(3);
        assertTrue(dec.lateral);
        assertEquals("mata_mata", dec.tipo);
        assertEquals(2, dec.entrantes);
        t.concluir(new FormatosTest.Falso());
        List<LinhaTabela> tab = t.tabela(0, 0);
        assertEquals(Set.of(tab.get(5).clubeId, tab.get(6).clubeId), new HashSet<>(dec.clubes), "6º x 7º");
        Confronto c = dec.confrontos.get(0);
        assertNotNull(c.perdedor);
        // caem o perdedor da decisão e o 8º
        assertEquals(Set.of(c.perdedor, tab.get(7).clubeId), new HashSet<>(ultimos(t.classificacao, 2)));
        assertEquals(t.fases.get(2).vivos.get(0), t.campeao);
    }

    @Test
    void equadorHexagonaisPorFaixaComPontosMantidos() {
        Torneio t = FormatosTest.torneio(ECU_1, 16);
        FaseExec seg = t.fases.get(1);
        assertTrue(seg.faixas);
        assertTrue(seg.herdaPontos);
        assertEquals(List.of(6, 4, 6), seg.tamanhosFaixas);
        assertFalse(t.temLaterais());
        t.concluir(new FormatosTest.Falso());
        List<LinhaTabela> p1 = t.tabela(0, 0);
        List<String> ordem1 = new ArrayList<>();
        for (LinhaTabela l : p1) ordem1.add(l.clubeId);
        assertEquals(new HashSet<>(ordem1.subList(0, 6)), new HashSet<>(seg.grupos.get(0)), "hexagonal do título = 1º–6º");
        assertEquals(new HashSet<>(ordem1.subList(6, 10)), new HashSet<>(seg.grupos.get(1)));
        assertEquals(new HashSet<>(ordem1.subList(10, 16)), new HashSet<>(seg.grupos.get(2)), "hexagonal do rebaixamento = 11º–16º");
        // pontos mantidos: 30 jogos da 1ª fase + 10 do hexagonal
        for (LinhaTabela l : t.tabela(1, 0)) assertEquals(40, l.jogos);
        List<LinhaTabela> baixo = t.tabela(1, 2);
        assertEquals(t.tabela(1, 0).get(0).clubeId, t.campeao, "campeão = 1º do hexagonal do título");
        assertEquals(List.of(baixo.get(4).clubeId, baixo.get(5).clubeId), ultimos(t.classificacao, 2), "caem os 2 últimos do hexagonal de baixo");
    }

    @Test
    void serieCSemFaseLateralNaoMuda() {
        Torneio t = FormatosTest.torneio(BRA_3, 20);
        assertFalse(t.temLaterais());
        for (FaseExec f : t.fases) assertFalse(f.faixas);
        t.concluir(new FormatosTest.Falso());
        List<LinhaTabela> p1 = t.tabela(0, 0);
        assertEquals(Set.of(p1.get(18).clubeId, p1.get(19).clubeId), new HashSet<>(ultimos(t.classificacao, 2)));
        assertEquals(t.fases.get(2).vivos.get(0), t.campeao);
    }

    @Test
    void leituraDoTexto() {
        assertArrayEquals(new int[]{1, 5, 6}, Torneio.especLateral("4 melhores de cada grupo à fase final; 5º e 6º de cada grupo ao quadrangular", false));
        assertArrayEquals(new int[]{1, 6, 7}, Torneio.especLateral("6º x 7º em ida e volta; perdedor cai.", true));
        assertArrayEquals(new int[]{2, 2}, Torneio.especLateral("2 últimos de cada grupo ao Quadrangular da Permanência.", false));
        assertArrayEquals(new int[]{3, 4}, Torneio.especLateral("4 clubes; 2 rebaixados à Série A2 2027.", true));
        assertArrayEquals(new int[]{0}, Torneio.especLateral("Turno e returno (6 rodadas); só o 1º permanece → 3 rebaixados.", true));
    }

    /** As competições com fase/grupo de rebaixamento do banco real: todas terminam, sem jogo duplo na data. */
    @Test
    void bancoRealTodasAsCompeticoesComRebaixamento() {
        Path banco = LongRun.acharRaiz().resolve("dados").resolve("mundo.sqlite");
        Assumptions.assumeTrue(Files.exists(banco), "sem o banco real");
        BancoMundo db = BancoMundo.carregar(banco);
        for (String id : List.of("est-rs", "est-sc", "est-ce", "est-rj", "est-ma")) {
            Torneio t = MedirRebaixamento.montar(db, id, 2026, 3);
            assertNotNull(t, id);
            assertTrue(t.temLaterais(), id + " tem fase lateral");
            t.concluir(new FormatosTest.Falso());
            assertTrue(t.encerrado, id);
            FaseExec lat = null;
            for (FaseExec f : t.fases) if (f.lateral) lat = f;
            assertTrue(lat.concluida && lat.clubes.size() >= 2, id + ": a fase lateral foi jogada");
            assertFalse(lat.clubes.contains(t.campeao), id);
            int reb = t.formato.rebaixados;
            List<String> caem = ultimos(t.classificacao, reb);
            if (!id.equals("est-ma")) for (String c : caem) assertTrue(lat.clubes.contains(c), id + ": rebaixado de fora da fase lateral " + c);
        }
        for (String id : List.of("ecu-1", "ecu-2", "bra-3", "col-1", "ven-1", "per-2", "bol-2", "col-2", "est-mg-3", "est-pe-2", "est-rn-2")) {
            Torneio t = MedirRebaixamento.montar(db, id, 2026, 3);
            assertNotNull(t, id);
            assertFalse(t.temLaterais(), id + " sem fase lateral");
            t.concluir(new FormatosTest.Falso());
            assertTrue(t.encerrado && t.campeao != null, id);
            assertEquals(t.participantes.size(), new HashSet<>(t.classificacao).size(), id);
        }
    }
}
