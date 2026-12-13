package br.futebas.ferramentas;

import br.futebas.dados.BancoMundo;
import br.futebas.mundo.Clube;
import br.futebas.mundo.Jogador;
import br.futebas.mundo.Mundo;
import br.futebas.mundo.Simulador;

import java.nio.file.Path;
import java.util.*;

/**
 * Jogos por temporada (pedido do dono, 20/11/2026: "alguns jogadores tão com muitos jogos"): simula a
 * 1ª temporada e mostra os jogadores com mais jogos, a distribuição e a média dos titulares por clube.
 * uso: MedirJogos [semente=1234]
 */
public final class MedirJogos {
    private MedirJogos() {}

    public static void main(String[] args) {
        Locale.setDefault(Locale.ROOT);
        long sem = args.length > 0 ? Long.parseLong(args[0]) : 1234;
        BancoMundo db = BancoMundo.carregar(LongRun.acharRaiz().resolve("dados").resolve("mundo.sqlite"));
        Simulador s = Simulador.novo(db, sem, null, "T");
        Mundo m = s.m;
        int ano = m.ano;
        Map<Integer, Integer> max = new HashMap<>();
        Map<Integer, String> clube = new HashMap<>();
        // por competição: o máximo de partidas de um clube (com a criação, antes de jogar)
        List<String> porT = new ArrayList<>();
        for (br.futebas.competicao.Torneio t : m.torneios) {
            Map<String, Integer> n = new HashMap<>();
            for (br.futebas.competicao.Partida p : t.partidas) { n.merge(p.mandante, 1, Integer::sum); n.merge(p.visitante, 1, Integer::sum); }
            int mx = n.values().stream().max(Integer::compare).orElse(0);
            if (mx >= 40) porT.add(String.format("%4d  %-12s %s (clubes %d, partidas %d)", mx, t.id, t.nome, n.size(), t.partidas.size()));
        }
        porT.sort(Comparator.reverseOrder());
        System.out.println("== competições com clube de 40+ partidas já criadas");
        porT.stream().limit(30).forEach(System.out::println);
        if (args.length > 1) return;
        while (m.ano == ano) {
            s.avancarSemana();
            if (m.ano != ano) break;
            for (Jogador j : m.jogadores) if (j.jogosTemp > 0 && j.jogosTemp >= max.getOrDefault(j.id, 0)) {
                max.put(j.id, j.jogosTemp);
                clube.put(j.id, j.clubeId);
            }
        }
        List<Map.Entry<Integer, Integer>> l = new ArrayList<>(max.entrySet());
        l.sort((a, b) -> b.getValue() - a.getValue());
        System.out.println("== top 40 jogos na temporada " + ano);
        for (int i = 0; i < Math.min(40, l.size()); i++) {
            Jogador j = m.jogador(l.get(i).getKey());
            if (j == null) { // aposentado/saiu do mundo durante a temporada
                System.out.printf("%3d  (jogador %d fora do mundo)%n", l.get(i).getValue(), l.get(i).getKey());
                continue;
            }
            Clube c = clube.get(j.id) == null ? null : m.clubes.get(clube.get(j.id));
            System.out.printf("%3d  %-28s %-4s %5.1f  %s%n", l.get(i).getValue(), j.nome, j.posicao, j.forca, c == null ? "-" : c.nome + " (" + c.pais + ")");
        }
        int[] faixa = new int[12];
        for (int v : max.values()) faixa[Math.min(11, v / 10)]++;
        System.out.println("== distribuição (jogos/10)");
        for (int i = 0; i < 12; i++) System.out.printf("%3d-%3d: %d%n", i * 10, i * 10 + 9, faixa[i]);
    }
}
