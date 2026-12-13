package br.futebas.competicao;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pedido do dono (20/11/2026): jogadores com 136 jogos na temporada. As divisões de baixo vinham como
 * tabela única de 30 a 68 clubes em turno e returno; agora viram grupos de até 20 (no máximo 38 jogos).
 */
class LigasRegionaisTest {

    static final String LIGA = "{\"participantes\":%d,\"promovidos\":4,\"rebaixados\":4,\"fases\":[{\"nome\":\"Pontos corridos\",\"tipo\":\"pontos_corridos\",\"turnos\":2}]}";

    static Map<String, Integer> jogosPorClube(Torneio t) {
        Map<String, Integer> n = new HashMap<>();
        for (Partida p : t.partidas) { n.merge(p.mandante, 1, Integer::sum); n.merge(p.visitante, 1, Integer::sum); }
        return n;
    }

    @Test
    void regionalligaDe68EmQuatroGrupos() {
        Torneio t = FormatosTest.torneio(String.format(LIGA, 68), 68);
        FaseExec f = t.fases.get(0);
        assertTrue(f.regional);
        assertEquals(4, f.numGrupos);
        for (List<String> g : f.grupos) assertEquals(17, g.size());
        assertEquals(34, t.totalDatas, "turno e returno de 17 (antes 134 datas)");
        t.concluir(new FormatosTest.Falso());
        for (int v : jogosPorClube(t).values()) assertEquals(32, v);
        // serpentina pela semeadura: os 4 mais fortes em grupos diferentes, grupos iguais em outra temporada
        Set<Integer> grupoDosCabecas = new HashSet<>();
        for (int i = 0; i < 4; i++) for (int g = 0; g < 4; g++) if (f.grupos.get(g).contains(t.participantes.get(i))) grupoDosCabecas.add(g);
        assertEquals(4, grupoDosCabecas.size());
        Torneio outro = FormatosTest.torneio(String.format(LIGA, 68), 68);
        assertEquals(f.grupos, outro.fases.get(0).grupos, "divisão determinística");
        // sobem os 4 líderes, caem os 4 últimos (um de cada grupo)
        Set<String> lideres = new HashSet<>(), ultimos = new HashSet<>();
        for (int g = 0; g < 4; g++) {
            List<LinhaTabela> tab = t.tabela(0, g);
            lideres.add(tab.get(0).clubeId);
            ultimos.add(tab.get(tab.size() - 1).clubeId);
        }
        assertEquals(lideres, new HashSet<>(t.classificacao.subList(0, 4)));
        assertEquals(ultimos, new HashSet<>(t.classificacao.subList(64, 68)));
        assertEquals(68, new HashSet<>(t.classificacao).size());
    }

    @Test
    void gruposDesiguaisOsUltimosDeTodosNoFim() {
        Torneio t = FormatosTest.torneio(String.format(LIGA, 63), 63);
        FaseExec f = t.fases.get(0);
        assertEquals(4, f.numGrupos);
        t.concluir(new FormatosTest.Falso());
        for (int v : jogosPorClube(t).values()) assertTrue(v <= 30, "grupos de 16: 30 jogos");
        Set<String> ultimos = new HashSet<>();
        for (int g = 0; g < 4; g++) {
            List<LinhaTabela> tab = t.tabela(0, g);
            ultimos.add(tab.get(tab.size() - 1).clubeId);
        }
        assertEquals(ultimos, new HashSet<>(t.classificacao.subList(59, 63)), "o último do grupo de 15 também cai");
    }

    @Test
    void ligasNormaisNaoMudam() {
        // Championship: 24 clubes, 46 jogos (real) continua tabela única
        Torneio eng = FormatosTest.torneio(String.format(LIGA, 24), 24);
        assertFalse(eng.fases.get(0).regional);
        assertEquals(1, eng.fases.get(0).numGrupos);
        assertEquals(46, eng.totalDatas);
        // copa e Kings não entram na regra
        Torneio copa = FormatosTest.torneio(String.format(LIGA, 40), 40);
        assertTrue(copa.fases.get(0).regional);
        copa.ambito = "copa_nacional";
        copa.fases.clear();
        copa.partidas.clear();
        copa.planejar();
        assertFalse(copa.fases.get(0).regional);
        // save antigo: sem o campo, tabela única
        assertFalse(new Gson().fromJson("{\"indice\":0,\"tipo\":\"pontos_corridos\"}", FaseExec.class).regional);
    }

    @Test
    void numeroDeGruposDoTextoEClassificadosDoTexto() {
        Torneio t = FormatosTest.torneio("{\"fases\":[{\"nome\":\"Liga\",\"tipo\":\"pontos_corridos\",\"turnos\":2,"
                + "\"observacoes\":\"Disputada em 3 grupos regionais.\"}]}", 48);
        assertEquals(3, t.fases.get(0).numGrupos);
        assertEquals(Integer.valueOf(8), Torneio.classificamDoTexto("Turno único, 19 rodadas. Top 8 avançam."));
        assertEquals(Integer.valueOf(4), Torneio.classificamDoTexto("os 4 melhores se classificam"));
        assertNull(Torneio.classificamDoTexto("Turno único, 13 rodadas."));
        // Colômbia: "Top 8 avançam" só no texto; antes as quartas tinham os 20 clubes
        Torneio col = FormatosTest.torneio("{\"fases\":["
                + "{\"nome\":\"Apertura - fase de classificação\",\"tipo\":\"especial\",\"observacoes\":\"Turno único. Top 8 avançam.\",\"fallback\":{\"tipo\":\"pontos_corridos\",\"turnos\":1}},"
                + "{\"nome\":\"Apertura - Quartas de final\",\"tipo\":\"mata_mata\",\"ida_volta\":true,\"desempate\":\"penaltis\"},"
                + "{\"nome\":\"Apertura - Semifinal\",\"tipo\":\"mata_mata\",\"ida_volta\":true,\"desempate\":\"penaltis\"},"
                + "{\"nome\":\"Apertura - Final\",\"tipo\":\"mata_mata\",\"ida_volta\":true,\"desempate\":\"penaltis\"},"
                + "{\"nome\":\"Finalización - fase de classificação\",\"tipo\":\"especial\",\"observacoes\":\"Turno único.\",\"fallback\":{\"tipo\":\"pontos_corridos\",\"turnos\":1}},"
                + "{\"nome\":\"Finalización - Quadrangulares semifinais\",\"tipo\":\"grupos\",\"grupos\":2,\"turnos\":2,\"classificam\":1},"
                + "{\"nome\":\"Finalización - Final\",\"tipo\":\"mata_mata\",\"ida_volta\":true,\"desempate\":\"penaltis\"}]}", 20);
        assertEquals(8, col.fases.get(1).entrantes, "quartas com 8");
        assertEquals(8, col.fases.get(5).entrantes, "quadrangulares com 8 (corte copiado do Apertura)");
    }
}
