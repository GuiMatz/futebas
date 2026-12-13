package br.futebas.ferramentas;

import br.futebas.competicao.Partida;
import br.futebas.competicao.Torneio;
import br.futebas.dados.BancoMundo;
import br.futebas.mundo.Clube;
import br.futebas.mundo.Jogador;
import br.futebas.mundo.Posicao;
import br.futebas.mundo.Simulador;
import br.futebas.mundo.Sonda;
import br.futebas.partida.EventoJogo;
import br.futebas.partida.ResultadoPartida;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Realismo do motor lance a lance no mundo real (11/12/2026): uma temporada inteira do banco, sem
 * humano, observando pela {@link Sonda} só os jogos de clubes lance a lance (os países detalhados).
 * Mede placares, chutes, pênaltis, cartões, gols por minuto, viradas, autores por posição, tipo de
 * jogada, assistências, zebras, efeito da expulsão e da posse, e o tempo da temporada. Cada linha traz
 * o alvo do futebol real (médias das 5 grandes ligas e do Brasileirão, 2018–2025).
 * <pre>uso: MedirRealismo [--semente 5] [--anos 1]</pre>
 */
public final class MedirRealismo implements Sonda {
    final Simulador s;
    long jogos, golsM, golsV, vm, emp, vv, zeroZero, umZero, umUm, doisUm, doisZero, cincoMais, margem3;
    long chutes, noAlvo, golsTotal;
    double xg;
    long penaltis, penaltisGol, amarelos, vermelhos, lesoes;
    final long[] faixa = new long[7]; // 1-15, 16-30, 31-45, 45+, 46-60, 61-75, 76-90, (90+ junto em [6] e contado à parte)
    long acrescimo2, acrescimo1, segundoTempo;
    long comGol, primeiroPerdeu, primeiroEmpatou, viradas, empateTardio, decisaoTardia;
    final long[] porSetor = new long[5]; // GOL, DEF, MEI, ATA, contra
    long defCabecaBolaParada, defGols;
    final long[] porJogada = new long[ResultadoPartida.JOGADAS_GOL.length];
    long assistidos, assistiveis;
    long des5, zebra5, emp5, des10, zebra10, emp10;
    long comVermelho, vermelhoV, vermelhoE, vermelhoD;
    long possesDif, posseV, posseE, posseD;
    long hattricks;
    final long[] porPosicao = new long[Posicao.values().length];
    long todos, todosGols, todosM, todosE;
    final Map<String, long[]> ligas = new TreeMap<>();

    MedirRealismo(Simulador s) {
        this.s = s;
    }

    static boolean ok(Torneio t) {
        return t != null && !"selecoes".equals(t.ambito) && !"amistoso".equals(t.ambito);
    }

    @Override
    public void partida(Torneio t, Partida p, ResultadoPartida r) {
        if (!ok(t) || r.chutes[0] + r.chutes[1] == 0) return; // só lance a lance
        int a = r.golsMandante, b = r.golsVisitante;
        todos++;
        todosGols += a + b;
        if (a > b) todosM++;
        else if (a == b) todosE++;
        // as medidas são das ligas (o alvo real é de liga); copas e estaduais só no total
        if (!"nacional".equals(t.ambito) || t.divisao == null || p.rodadaMata >= 0) return;
        jogos++;
        golsM += a;
        golsV += b;
        if (a > b) vm++;
        else if (a == b) emp++;
        else vv++;
        int lo = Math.min(a, b), hi = Math.max(a, b);
        if (a == 0 && b == 0) zeroZero++;
        if (hi == 1 && lo == 0) umZero++;
        if (hi == 1 && lo == 1) umUm++;
        if (hi == 2 && lo == 1) doisUm++;
        if (hi == 2 && lo == 0) doisZero++;
        if (a + b >= 5) cincoMais++;
        if (hi - lo >= 3) margem3++;
        chutes += r.chutes[0] + r.chutes[1];
        noAlvo += r.noGol[0] + r.noGol[1];
        golsTotal += a + b;
        xg += r.xgMandante + r.xgVisitante;
        amarelos += r.amarelos.size();
        vermelhos += r.vermelhos.size();
        lesoes += r.lesoes.size();
        if (t.divisao != null && t.divisao == 1 && "nacional".equals(t.ambito) && p.rodadaMata < 0) {
            long[] l = ligas.computeIfAbsent(t.pais + "-1", k -> new long[6]);
            l[0]++;
            l[1] += a + b;
            if (a > b) l[2]++;
            else if (a == b) l[3]++;
            else l[4]++;
            l[5] += r.amarelos.size();
        }
        // eventos em ordem: minuto dos gols, primeiro gol, viradas, gols tardios, pênaltis, expulsão
        int[] pl = new int[2];
        int primeiro = -1, vermelhoLado = -1, vermelhos = 0;
        boolean virou = false;
        boolean[] atras = new boolean[2];
        for (EventoJogo e : r.eventos) {
            switch (e.tipo()) {
                case "penalti_gol" -> {
                    penaltis++;
                    penaltisGol++;
                }
                case "penalti_perdido" -> penaltis++;
                case "vermelho" -> {
                    vermelhos++;
                    if (vermelhoLado < 0) vermelhoLado = e.lado();
                }
                default -> {}
            }
            if (!e.gol()) continue;
            int m = e.minuto(), ac = e.acrescimo();
            int f = m <= 15 ? 0 : m <= 30 ? 1 : m <= 45 && ac == 0 ? 2 : m == 45 ? 3 : m <= 60 ? 4 : m <= 75 ? 5 : 6;
            faixa[f]++;
            if (m > 45) segundoTempo++;
            if (ac > 0) {
                if (m == 45) acrescimo1++;
                else acrescimo2++;
            }
            int antes = Integer.compare(pl[0], pl[1]);
            pl[e.lado()]++;
            int depois = Integer.compare(pl[0], pl[1]);
            if (primeiro < 0) primeiro = e.lado();
            if (m >= 85 && depois == 0) empateTardio++;
            if (m >= 85 && depois != 0 && antes == 0) decisaoTardia++;
            for (int x = 0; x < 2; x++) {
                if (pl[x] < pl[1 - x]) atras[x] = true;
                if (pl[x] > pl[1 - x] && atras[x]) virou = true;
            }
        }
        if (primeiro >= 0) {
            comGol++;
            int res = Integer.compare(primeiro == 0 ? a : b, primeiro == 0 ? b : a);
            if (res < 0) primeiroPerdeu++;
            else if (res == 0) primeiroEmpatou++;
        }
        if (virou) viradas++;
        if (vermelhos == 1) {
            comVermelho++;
            int res = Integer.compare(vermelhoLado == 0 ? a : b, vermelhoLado == 0 ? b : a);
            if (res > 0) vermelhoV++;
            else if (res == 0) vermelhoE++;
            else vermelhoD++;
        }
        // autores, jogadas, assistências
        Map<Integer, Integer> porAutor = new java.util.HashMap<>();
        for (int[] g : r.gols) {
            int jog = g.length > 5 ? g[5] : 0;
            porJogada[jog]++;
            if (g[4] == 1) {
                porSetor[4]++;
                continue;
            }
            if (porAutor.merge(g[1], 1, Integer::sum) == 3) hattricks++;
            Jogador j = g[1] >= 0 ? s.m.jogador(g[1]) : null;
            if (j != null) {
                Posicao po = j.posicao;
                int k = po == Posicao.GOL ? 0 : po.setor == 'D' ? 1 : po.setor == 'M' ? 2 : 3;
                porPosicao[po.ordinal()]++;
                porSetor[k]++;
                if (k == 1) {
                    defGols++;
                    String nome = ResultadoPartida.JOGADAS_GOL[jog];
                    if (nome.equals("cabeca") || nome.equals("escanteio") || nome.equals("falta") || nome.equals("falta_cabeca") || nome.equals("penalti")) defCabecaBolaParada++;
                }
            }
            if (jog != 6) { // pênalti não tem assistência
                assistiveis++;
                if (g[3] != 0) assistidos++;
            }
        }
        // zebras pela força do clube
        Clube cm = s.m.clube(p.mandante), cv = s.m.clube(p.visitante);
        if (cm != null && cv != null) {
            double d = cm.nivel() - cv.nivel();
            int fraco = d > 0 ? 1 : 0;
            int res = Integer.compare(fraco == 0 ? a : b, fraco == 0 ? b : a);
            if (Math.abs(d) >= 5) {
                des5++;
                if (res > 0) zebra5++;
                else if (res == 0) emp5++;
            }
            if (Math.abs(d) >= 10) {
                des10++;
                if (res > 0) zebra10++;
                else if (res == 0) emp10++;
            }
        }
        if (r.posse[0] != r.posse[1]) {
            possesDif++;
            int lado = r.posse[0] > r.posse[1] ? 0 : 1;
            int res = Integer.compare(lado == 0 ? a : b, lado == 0 ? b : a);
            if (res > 0) posseV++;
            else if (res == 0) posseE++;
            else posseD++;
        }
    }

    static String pc(double x, double n) {
        return String.format(Locale.ROOT, "%.1f%%", n == 0 ? 0 : 100 * x / n);
    }

    static String f2(double x) {
        return String.format(Locale.ROOT, "%.2f", x);
    }

    void linha(String nome, String valor, String alvo) {
        System.out.printf(Locale.ROOT, "| %-44s | %-12s | %-18s |%n", nome, valor, alvo);
    }

    void relatorio(double segundos) {
        double n = jogos;
        long g = golsTotal;
        System.out.println("| Medida | Motor | Alvo (real) |");
        System.out.println("|---|---|---|");
        linha("Todos os jogos lance a lance (gols, M/E/V)", todos + ": " + f2((double) todosGols / todos) + ", " + pc(todosM, todos) + " / " + pc(todosE, todos) + " / " + pc(todos - todosM - todosE, todos), "");
        linha("Jogos de liga lance a lance", String.valueOf(jogos), "");
        linha("Gols por jogo", f2(g / n), "2,5–2,8");
        linha("Gols mandante x visitante", f2(golsM / n) + " x " + f2(golsV / n), "~1,50 x 1,20");
        linha("Mandante / empate / visitante", pc(vm, n) + " / " + pc(emp, n) + " / " + pc(vv, n), "45 / 26 / 29");
        linha("0 x 0", pc(zeroZero, n), "7–9%");
        linha("1 x 0 (qualquer lado)", pc(umZero, n), "~15–17%");
        linha("1 x 1", pc(umUm, n), "~11–12%");
        linha("2 x 1 (qualquer lado)", pc(doisUm, n), "~13–15%");
        linha("2 x 0 (qualquer lado)", pc(doisZero, n), "~10–11%");
        linha("5+ gols no jogo", pc(cincoMais, n), "~9–12%");
        linha("Vitória por 3+ gols", pc(margem3, n), "~10–13%");
        linha("Chutes por jogo (total)", f2(chutes / n), "24–26");
        linha("Chutes no alvo", pc(noAlvo, chutes), "33–36%");
        linha("Conversão (gols/chutes)", pc(g, chutes), "10–11%");
        linha("xG do motor / gols", f2(xg / Math.max(1, g)), "~1,0");
        linha("Pênaltis por jogo", f2(penaltis / n), "0,25–0,32");
        linha("Pênaltis convertidos", pc(penaltisGol, penaltis), "75–78%");
        linha("Amarelos por jogo", f2(amarelos / n), "4–5");
        linha("Vermelhos por jogo", f2(vermelhos / n), "0,10–0,15");
        linha("Lesões no jogo (por jogo)", f2(lesoes / n), "(Brasfoot ~0,24)");
        String[] nf = {"1–15", "16–30", "31–45", "45+", "46–60", "61–75", "76–90+"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < faixa.length; i++) sb.append(nf[i]).append(' ').append(pc(faixa[i], g)).append(i < faixa.length - 1 ? ", " : "");
        System.out.println("Gols por faixa: " + sb);
        linha("Gols no 2º tempo", pc(segundoTempo, g), "54–57%");
        linha("Gols nos acréscimos (1º / 2º)", pc(acrescimo1, g) + " / " + pc(acrescimo2, g), "~2–3% / 5–7%");
        linha("Gols de 76' em diante (com acréscimos)", pc(faixa[6], g), "~21–24%");
        linha("Quem marca 1º: perde / empata", pc(primeiroPerdeu, comGol) + " / " + pc(primeiroEmpatou, comGol), "~13–15% / ~20–23%");
        linha("Jogos com virada (ficou atrás e passou à frente)", pc(viradas, n), "~8–10%");
        linha("Empate aos 85'+ (jogos)", pc(empateTardio, n), "~4–6%");
        linha("Gol da vitória aos 85'+ (desempata)", pc(decisaoTardia, n), "~5–7%");
        long semContra = porSetor[0] + porSetor[1] + porSetor[2] + porSetor[3];
        linha("Gols de atacantes (CA/PE/PD)", pc(porSetor[3], g), "~50–55%");
        linha("Gols de meio-campistas", pc(porSetor[2], g), "~28–32%");
        linha("Gols de defensores (ZAG/LD/LE)", pc(porSetor[1], g), "10–15%");
        linha("Gols contra", pc(porSetor[4], g), "~2,5–3,5%");
        StringBuilder ps = new StringBuilder();
        for (Posicao po : Posicao.values()) ps.append(po.name()).append(' ').append(pc(porPosicao[po.ordinal()], g)).append("  ");
        System.out.println("Gols por posição natural: " + ps);
        linha("Defensores: de cabeça/bola parada", pc(defCabecaBolaParada, defGols), "~55–65%");
        for (int i = 0; i < porJogada.length; i++) linha("Jogada: " + ResultadoPartida.JOGADAS_GOL[i], pc(porJogada[i], g), alvoJogada(i));
        linha("Gols com assistência (sem pênalti)", pc(assistidos, assistiveis), "~70–75%");
        linha("Hat-tricks por 100 jogos", f2(100.0 * hattricks / n), "~2–3");
        linha("Mais fraco por 5+ vence / empata", pc(zebra5, des5) + " / " + pc(emp5, des5), "~20–25% / ~25%");
        linha("Mais fraco por 10+ vence / empata", pc(zebra10, des10) + " / " + pc(emp10, des10), "~10–15% / ~20%");
        linha("Time com 1 expulso: V / E / D", pc(vermelhoV, comVermelho) + " / " + pc(vermelhoE, comVermelho) + " / " + pc(vermelhoD, comVermelho),
                "~22 / 25 / 53");
        linha("Mais posse: V / E / D", pc(posseV, possesDif) + " / " + pc(posseE, possesDif) + " / " + pc(posseD, possesDif), "(fraco no real)");
        System.out.println();
        System.out.println("1ª divisão por país (jogos, gols/jogo, M/E/V, amarelos/jogo):");
        ligas.forEach((k, l) -> {
            if (l[0] >= 100) System.out.printf(Locale.ROOT, "  %-8s %5d  %.2f  %s/%s/%s  %.2f%n", k, l[0], (double) l[1] / l[0], pc(l[2], l[0]), pc(l[3], l[0]), pc(l[4], l[0]), (double) l[5] / l[0]);
        });
        System.out.printf(Locale.ROOT, "Tempo da temporada: %.1f s (%d detalhadas, %d rápidas)%n", segundos, s.partidasDetalhadas, s.partidasRapidas);
    }

    static String alvoJogada(int i) {
        return switch (ResultadoPartida.JOGADAS_GOL[i]) {
            case "cabeca" -> "cab. total ~15–18%";
            case "escanteio" -> "~8–11%";
            case "penalti" -> "~9–11%";
            case "falta" -> "~2–3%";
            case "falta_cabeca" -> "~3–5%";
            case "fora" -> "~12–16%";
            case "contra_ataque" -> "~8–12%";
            default -> "";
        };
    }

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.ROOT);
        long semente = 5;
        int anos = 1;
        for (int i = 0; i + 1 < args.length; i += 2) {
            if (args[i].equals("--semente")) semente = Long.parseLong(args[i + 1]);
            if (args[i].equals("--anos")) anos = Integer.parseInt(args[i + 1]);
        }
        BancoMundo db = BancoMundo.carregar(LongRun.acharRaiz().resolve("dados").resolve("mundo.sqlite"));
        long t0 = System.nanoTime();
        Simulador s = Simulador.novo(db, semente, null, null);
        System.out.printf(Locale.ROOT, "Mundo criado em %.1f s%n", (System.nanoTime() - t0) / 1e9);
        MedirRealismo med = new MedirRealismo(s);
        Sonda.Atual.s = med;
        long t1 = System.nanoTime();
        for (int a = 0; a < anos; a++) s.avancarTemporada();
        double seg = (System.nanoTime() - t1) / 1e9;
        Sonda.Atual.s = null;
        med.relatorio(seg);
    }
}
