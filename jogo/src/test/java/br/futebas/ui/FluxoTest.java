package br.futebas.ui;

import br.futebas.Fixture;
import br.futebas.Jogo;
import br.futebas.competicao.Partida;
import br.futebas.historia.Historia;
import br.futebas.partida.Lance;
import br.futebas.ui.modelo.AcompanhamentoPartida;
import br.futebas.ui.modelo.Fluxo;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** O laço do jogo da interface (sem JavaFX): uma temporada inteira de técnico, ao vivo e com troca. */
class FluxoTest {

    /** Um clube da Série A de 2026 no banco de teste. */
    static String clubeSerieA() {
        for (Jogo.OpcaoClube o : Jogo.clubesDisponiveis(Fixture.banco())) if (Integer.valueOf(1).equals(o.divisao())) return o.id();
        throw new IllegalStateException("sem Série A no banco de teste");
    }

    @Test
    void temporadaInteiraPelaInterface() {
        String clube = clubeSerieA();
        Jogo j = Jogo.novoJogo(Fixture.banco(), 1234, clube, "Técnico");
        Fluxo f = new Fluxo(j);
        List<AcompanhamentoPartida.Estado> estados = new ArrayList<>();
        int[] ordenou = {0};
        AcompanhamentoPartida[] ref = new AcompanhamentoPartida[1];
        ref[0] = new AcompanhamentoPartida(clube, AcompanhamentoPartida.Velocidade.INSTANTANEA, e -> {
            estados.add(e);
            // primeira partida: no minuto 60, o técnico troca o pior de linha pelo primeiro do banco
            if (ordenou[0] == 0 && e.meuLado() >= 0 && e.minuto() == 60 && !e.intervalo() && !e.banco().isEmpty()) {
                var sai = e.emCampo().stream().filter(a -> a.vaga() != br.futebas.mundo.Posicao.GOL).findFirst().orElseThrow();
                ref[0].substituir(sai.id(), e.banco().get(0).id());
                ordenou[0] = 1;
            }
        });
        Fluxo.ResumoTemporada fim = null;
        int jogos = 0;
        boolean viuTroca = false;
        for (int i = 0; i < 200 && fim == null; i++) {
            Fluxo.Rodada r = f.jogarProximaRodada(ref[0]);
            jogos += r.meusJogos().size();
            for (var res : r.narradas()) for (Lance l : res.lances) if ("substituicao".equals(l.tipo) && l.texto.contains(j.meuClube() == null ? "?" : j.meuClube().nome)) viuTroca = true;
            if (r.jogou()) {
                Partida p = r.meusJogos().get(0);
                assertTrue(p.jogada);
                assertNotNull(f.torneioDe(p));
            }
            fim = r.fimDeTemporada();
            if (r.demitido()) fim = f.avancarTemporada();
        }
        assertNotNull(fim, "a temporada terminou");
        assertEquals(br.futebas.Balanceamento.ANO_INICIAL, fim.ano());
        assertEquals((br.futebas.Balanceamento.ANO_INICIAL + 1), j.ano());
        assertTrue(jogos > 20, "jogou a temporada: " + jogos);
        assertTrue(ordenou[0] == 1, "houve oportunidade de troca");
        assertTrue(viuTroca, "a troca pedida pela interface entrou na narração");
        assertFalse(estados.isEmpty());
        assertTrue(estados.stream().anyMatch(AcompanhamentoPartida.Estado::terminado));
        assertFalse(fim.campeoes().isEmpty());
        for (Historia.Titulo t : fim.campeoes()) assertEquals(br.futebas.Balanceamento.ANO_INICIAL, t.ano);
        assertNotNull(fim.veredito());
        // segunda temporada começa normalmente
        Fluxo.Rodada r = f.jogarProximaRodada(null);
        assertEquals((br.futebas.Balanceamento.ANO_INICIAL + 1), r.ano());
    }

    // acompanharSemMexerNaoMudaOMundo saiu em 20/11/2026: com a regra do dono "meu time nunca deve
    // trocar sozinho", acompanhar ao vivo (sem o auxiliar trocando) pode dar outro placar que simular.
    // A regra nova está em TrocasNoMotorTest.ladoHumanoAoVivoNaoTrocaSozinho.

    @Test
    void soAssistirComManchetes() {
        Jogo j = Jogo.novoJogo(Fixture.banco(), 5, null, null);
        Fluxo f = new Fluxo(j);
        Fluxo.ResumoTemporada r = f.avancarTemporada();
        assertNotNull(r);
        assertFalse(f.manchetesNovas().isEmpty());
        assertTrue(f.manchetesNovas().isEmpty(), "manchetes não se repetem");
    }
}
