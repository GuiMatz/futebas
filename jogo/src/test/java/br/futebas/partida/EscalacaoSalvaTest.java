package br.futebas.partida;

import br.futebas.financas.Financas;
import br.futebas.mundo.Clube;
import br.futebas.mundo.Jogador;
import br.futebas.mundo.Mundo;
import br.futebas.mundo.Posicao;
import br.futebas.mundo.StatusJogador;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pedido do dono (13/12/2026): a escalação automática fica salva (reforço e Sub-20 não entram
 * sozinhos), a posição secundária não é punida duas vezes e o elenco parado entra em recesso.
 */
class EscalacaoSalvaTest {

    private static Jogador add(Mundo m, Clube c, String nome, Posicao p, double forca) {
        Jogador j = m.novoJogador();
        j.nome = nome;
        j.nomeConhecido = nome;
        j.posicao = p;
        j.status = StatusJogador.PROFISSIONAL;
        j.clubeId = c.id;
        j.anoNasc = 1975;
        j.moral = 65;
        j.forca = forca;
        c.elenco.add(j.id);
        return j;
    }

    private static Clube clube(String id, boolean humano) {
        Clube c = new Clube();
        c.id = id;
        c.nome = id;
        c.humano = humano;
        c.tatica.formacao = "4-4-2";
        return c;
    }

    private static Mundo mundoCom(Clube c) {
        Mundo m = new Mundo();
        m.ano = 2002;
        m.clubes.put(c.id, c);
        return m;
    }

    private static void elencoBasico(Mundo m, Clube c) {
        add(m, c, "Goleiro", Posicao.GOL, 70);
        add(m, c, "Goleiro reserva", Posicao.GOL, 60);
        add(m, c, "LD", Posicao.LD, 70);
        add(m, c, "LE", Posicao.LE, 70);
        add(m, c, "Z1", Posicao.ZAG, 70);
        add(m, c, "Z2", Posicao.ZAG, 70);
        add(m, c, "VOL", Posicao.VOL, 70);
        add(m, c, "MC", Posicao.MC, 70);
        add(m, c, "PE", Posicao.PE, 70);
        add(m, c, "PD", Posicao.PD, 70);
        add(m, c, "CA1", Posicao.CA, 70);
        add(m, c, "CA2", Posicao.CA, 70);
        add(m, c, "Reserva 1", Posicao.MC, 60);
        add(m, c, "Reserva 2", Posicao.ZAG, 60);
    }

    private static Escalado de(TimePartida t, Jogador j) {
        return t.titulares.stream().filter(e -> e.id == j.id).findFirst().orElse(null);
    }

    @Test
    void oitentaNaSecundariaGanhaDoSetentaEQuatroNatural() {
        Clube c = clube("sec", false);
        Mundo m = mundoCom(c);
        add(m, c, "Goleiro", Posicao.GOL, 70);
        add(m, c, "LD", Posicao.LD, 70);
        add(m, c, "Z1", Posicao.ZAG, 85);
        add(m, c, "Z2", Posicao.ZAG, 85);
        Jogador versatil = add(m, c, "Zagueiro que joga na lateral", Posicao.ZAG, 80);
        versatil.posicoesSec.add(Posicao.LE);
        Jogador lateral = add(m, c, "Lateral esquerdo", Posicao.LE, 74);
        add(m, c, "VOL", Posicao.VOL, 70);
        add(m, c, "MC", Posicao.MC, 70);
        add(m, c, "PE", Posicao.PE, 70);
        add(m, c, "PD", Posicao.PD, 70);
        add(m, c, "CA1", Posicao.CA, 70);
        add(m, c, "CA2", Posicao.CA, 70);
        TimePartida t = Escalador.montar(m, c, 3);
        Escalado e = de(t, versatil);
        assertNotNull(e, "o 80 joga");
        assertEquals(Posicao.LE, e.vaga, "na posição secundária dele");
        assertNull(de(t, lateral), "o 74 natural fica no banco");
    }

    @Test
    void escalacaoAutomaticaFicaSalvaEReforcoNaoEntraSozinho() {
        Clube c = clube("humano", true);
        Mundo m = mundoCom(c);
        elencoBasico(m, c);
        assertTrue(Escalador.salvarAutomatica(m, c, 3, 7));
        assertEquals(11, c.tatica.titulares.size());
        List<Integer> antes = List.copyOf(c.tatica.titulares);
        Jogador reforco = add(m, c, "Reforço craque", Posicao.CA, 95);
        TimePartida t = Escalador.montar(m, c, 3, 7);
        assertNull(de(t, reforco), "a contratação não entra de titular sozinha");
        assertEquals(antes, c.tatica.titulares);
        // o botão de novo: aí sim ele entra
        assertTrue(Escalador.salvarAutomatica(m, c, 3, 7));
        assertTrue(c.tatica.titulares.contains(reforco.id));
    }

    @Test
    void sub20MarcadoNaoEntraNoTimeSalvo() {
        Clube c = clube("base", true);
        Mundo m = mundoCom(c);
        elencoBasico(m, c);
        assertTrue(Escalador.fixarEscalacao(m, c, 3, 7));
        Jogador garoto = m.novoJogador();
        garoto.nome = garoto.nomeConhecido = "Garoto";
        garoto.posicao = Posicao.CA;
        garoto.status = StatusJogador.BASE;
        garoto.clubeId = c.id;
        garoto.anoNasc = 1984;
        garoto.moral = 65;
        garoto.forca = 92;
        garoto.noSub20 = true;
        c.base.add(garoto.id);
        c.tatica.usarSub20 = true;
        assertFalse(Escalador.fixarEscalacao(m, c, 3, 7), "já tem escalação salva");
        assertNull(de(Escalador.montar(m, c, 3, 7), garoto), "marcar Sub-20 não põe o garoto de titular");
    }

    @Test
    void trocarFormacaoMantemOsMesmosOnze() {
        Clube c = clube("formacao", true);
        Mundo m = mundoCom(c);
        elencoBasico(m, c);
        assertTrue(Escalador.salvarAutomatica(m, c, 3, 7));
        var antes = new HashSet<>(c.tatica.titulares);
        add(m, c, "Reforço", Posicao.MEI, 95);
        Escalador.remapearFormacao(m, c, "4-3-3");
        assertEquals("4-3-3", c.tatica.formacao);
        assertEquals(11, c.tatica.titulares.size());
        assertEquals(antes, new HashSet<>(c.tatica.titulares), "os mesmos 11, só redistribuídos");
    }

    @Test
    void recessoSoComElencoParadoESemJogoPerto() {
        assertTrue(Financas.recesso(100, 90, -1), "10 semanas parado e nada marcado");
        assertTrue(Financas.recesso(100, 90, 110), "próximo jogo longe");
        assertFalse(Financas.recesso(100, 90, 103), "jogo daqui a 3 semanas: paga");
        assertFalse(Financas.recesso(100, 95, -1), "parado há pouco tempo: paga");
    }
}
