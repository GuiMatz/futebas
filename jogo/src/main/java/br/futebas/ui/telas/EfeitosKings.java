package br.futebas.ui.telas;

import br.futebas.partida.EventoJogo;
import br.futebas.ui.comp.Ui;
import javafx.scene.Node;
import javafx.scene.control.Label;

import java.util.ArrayList;
import java.util.List;

/**
 * O que está valendo agora em cada lado do jogo da Kings (11/12/2026, tela mais clara): Gol Duplo da
 * carta (4 min), jogador estrela, suspenso pela carta (4 min) e cartões (amarelo 2 min, vermelho 5 min
 * com um a menos). Lê os eventos do motor (a tela não mexe no jogo) e dá os selos de cada time, com
 * a contagem ("volta em 3'"), e os textos da fase para o placar e a narração.
 */
final class EfeitosKings {
    private final String[] estrela = new String[2], suspenso = new String[2];
    private final int[] suspensoAte = new int[2], golDuploAte = {-1, -1};
    /** Cartões em curso: {lado, até} e o nome. */
    private final List<int[]> cartoes = new ArrayList<>();
    private final List<String> cartaoNome = new ArrayList<>(), cartaoTipo = new ArrayList<>();

    void limpar() {
        for (int s = 0; s < 2; s++) {
            estrela[s] = null;
            suspenso[s] = null;
            golDuploAte[s] = -1;
        }
        cartoes.clear();
        cartaoNome.clear();
        cartaoTipo.clear();
    }

    /** Um evento novo do motor (na ordem). */
    void evento(EventoJogo e) {
        int lado = e.lado();
        if (lado < 0 || lado > 1) return;
        String q = e.jogador() == null ? "" : e.jogador();
        switch (e.tipo()) {
            case "jogador_estrela" -> estrela[lado] = q;
            case "suspensao" -> {
                suspenso[lado] = q;
                suspensoAte[lado] = e.minuto() + 4;
            }
            case "suspensao_fim" -> suspenso[lado] = null;
            case "carta_usada" -> {
                if (q.equals("Gol Duplo") || q.endsWith("→ Gol Duplo")) golDuploAte[lado] = e.minuto() + 4;
            }
            case "amarelo", "vermelho" -> {
                boolean am = e.tipo().equals("amarelo");
                cartoes.add(new int[] {lado, e.minuto() + (am ? 2 : 5)});
                cartaoNome.add(q);
                cartaoTipo.add(e.tipo());
            }
            default -> { }
        }
    }

    /** Selos do lado agora (vazio = nada em curso). No match ball e no shoot out só o jogador estrela vale. */
    List<Node> selos(int lado, int minuto, boolean decisao) {
        List<Node> l = new ArrayList<>();
        if (!decisao && minuto < golDuploAte[lado])
            l.add(selo("GOL DUPLO da carta · mais " + (golDuploAte[lado] - minuto) + "'", "kings-selo-ouro"));
        if (estrela[lado] != null) l.add(selo("★ " + estrela[lado] + " · gols valem 2", "kings-selo-estrela"));
        if (!decisao && suspenso[lado] != null)
            l.add(selo("Suspenso: " + suspenso[lado] + " · volta em " + Math.max(1, suspensoAte[lado] - minuto) + "'", "kings-selo-alerta"));
        if (!decisao) for (int i = 0; i < cartoes.size(); i++) {
            int[] c = cartoes.get(i);
            if (c[0] != lado || minuto >= c[1]) continue;
            boolean am = "amarelo".equals(cartaoTipo.get(i));
            String quem = cartaoNome.get(i).isBlank() ? "" : cartaoNome.get(i) + " · ";
            l.add(selo((am ? "Amarelo: " : "Vermelho: ") + quem + "um a menos por " + (c[1] - minuto) + "'", am ? "kings-selo-amarelo" : "kings-selo-vermelho"));
        }
        return l;
    }

    private static Label selo(String t, String classe) {
        Label x = Ui.rotulo(t, "kings-selo", classe);
        x.setWrapText(true);
        x.setMinWidth(0);
        return x;
    }

    // ------------------------------------------------------------------ textos da fase
    /** Tipo da fase para as cores: rampa, normal, gol_duplo, dado, match_ball, shootout ou fim. */
    static String tipo(String fase, boolean shootout, boolean fim) {
        if (fim) return "fim";
        if (shootout) return "shootout";
        return fase == null ? "normal" : fase;
    }

    /** O selo grande da fase, embaixo do relógio: "RAMPA · 2 CONTRA 2", "GOL DUPLO · TODO GOL VALE 2"... */
    static String selo(String tipo, String dado, int emCampoA, int emCampoB, int alvo) {
        return switch (tipo) {
            case "rampa" -> "RAMPA · " + Math.max(emCampoA, emCampoB) + " CONTRA " + Math.max(emCampoA, emCampoB);
            case "gol_duplo" -> "GOL DUPLO · TODO GOL VALE 2";
            case "dado" -> "DADO · " + (dado == null ? "" : dado.replace("v", " CONTRA "));
            case "match_ball" -> "MATCH BALL · QUEM CHEGAR A " + alvo + " VENCE";
            case "shootout" -> "SHOOT OUT";
            case "fim" -> "FIM DE JOGO";
            default -> emCampoA == emCampoB ? "7 CONTRA 7" : emCampoA + " CONTRA " + emCampoB;
        };
    }

    /**
     * A linha embaixo da linha do tempo, à esquerda: quantos em campo e se carta e presidente estão
     * liberados agora (ou como a decisão funciona).
     */
    static String emCampo(String tipo, int a, int b, int min) {
        String campo = a + " x " + b + " em campo";
        return switch (tipo) {
            case "rampa" -> campo + " · entra mais um por time a cada minuto";
            case "gol_duplo", "dado" -> campo + " · carta e presidente pausados até o 23'";
            case "match_ball" -> "O campo encolhe a cada minuto: 5v5, 4v4… até 1v1 com goleiro";
            case "shootout" -> "Saída do meio-campo contra o goleiro · 5 para cada lado, depois morte súbita";
            case "fim" -> "";
            default -> campo + " · carta e presidente liberados até o " + (min < 17 ? "16'" : "35'");
        };
    }

    /** O que vem a seguir, pelo relógio da Kings (rampa 0–4, gol duplo 17–19, dado 20–22, fim do tempo 36). */
    static String proximo(int min, String tipo) {
        if ("shootout".equals(tipo)) return "Vence quem fizer mais";
        if ("fim".equals(tipo)) return "";
        if ("match_ball".equals(tipo)) return "O líder fecha com 1 gol; o outro precisa virar";
        if ("gol_duplo".equals(tipo) && min >= 20) return "Intervalo: depois o dado decide quantos jogam até o 23'";
        if (min < 5) return "7 contra 7 em " + (5 - min) + "' · cartas liberadas no 5'";
        if (min < 17) return "Gol duplo em " + (17 - min) + "'";
        if (min < 20) return "Intervalo e dado em " + (20 - min) + "'";
        if (min < 23) return "Todos de volta (7v7) em " + (23 - min) + "'";
        return "Fim do tempo em " + (36 - min) + "' · depois match ball ou shoot out";
    }
}
