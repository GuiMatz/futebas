package br.futebas.selecao;

import br.futebas.Fixture;
import br.futebas.competicao.Torneio;
import br.futebas.mundo.Simulador;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Eliminatórias, Liga das Nações (com acesso), Finalíssima e Copa pelas eliminatórias. */
class CompeticoesSelecoesTest {

    static Torneio achar(Simulador s, String id, int ano) {
        for (List<Torneio> l : List.of(s.m.torneios, s.m.torneiosAnteriores)) for (Torneio t : l) if (t.id.equals(id) && t.ano == ano) return t;
        return null;
    }

    @Test
    void cicloDeSelecoes() {
        Simulador s = Simulador.novo(Fixture.banco(), 17, null, null);
        // fase de liga nos anos pares: no 1º ano (2027) não há finais (a fase de liga real de 2026 não está no banco)
        int anoNl = br.futebas.Balanceamento.ANO_INICIAL % 2 == 0 ? br.futebas.Balanceamento.ANO_INICIAL : br.futebas.Balanceamento.ANO_INICIAL + 1;
        while (s.m.ano < anoNl) s.avancarTemporada();
        Torneio nlA = achar(s, Selecoes.NATIONS_UEFA + "-a", anoNl);
        assertNotNull(nlA, "Liga das Nações A em " + anoNl);
        assertTrue(nlA.datasFifa);
        while (s.m.ano < anoNl + 2) s.avancarTemporada();
        assertNotNull(achar(s, Selecoes.NATIONS_UEFA, anoNl + 1), "finais da Liga das Nações em " + (anoNl + 1));
        while (s.m.ano < 2029) s.avancarTemporada();
        assertFalse(s.m.divisaoNations.isEmpty());
        Torneio elim = achar(s, Selecoes.idEliminatorias("CONMEBOL"), 2029);
        assertNotNull(elim, "eliminatórias no ano anterior à Copa");
        while (s.m.ano < 2030 || s.m.semana < 3) s.avancarSemana();
        Torneio copa = achar(s, Selecoes.COPA, 2030);
        assertNotNull(copa);
        Torneio e = achar(s, Selecoes.idEliminatorias("CONMEBOL"), 2029);
        assertTrue(e.encerrado);
        assertTrue(copa.participantes.contains(e.classificacao.get(0)), "o 1º das eliminatórias vai à Copa");
    }
}
