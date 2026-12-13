package br.futebas.ferramentas;

import br.futebas.competicao.Executor;
import br.futebas.competicao.FaseExec;
import br.futebas.competicao.LinhaTabela;
import br.futebas.competicao.Partida;
import br.futebas.competicao.Torneio;
import br.futebas.dados.BancoMundo;
import br.futebas.dados.Db;
import br.futebas.mundo.Rng;
import br.futebas.partida.ResultadoPartida;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Confere as competições com fase/grupo de rebaixamento do banco real: monta cada formato com clubes de
 * mentira, joga a temporada (placares sorteados) e mostra as fases (laterais e por faixa), a tabela da
 * fase lateral, o campeão e quem caiu. Também checa que nenhum clube joga duas vezes na mesma data e que
 * todas as fases terminaram.
 *
 * <p>uso: bash tools/motor.sh ferramentas.MedirRebaixamento [id[:ano] ...]
 */
public final class MedirRebaixamento {
    static final String[] PADRAO = {"bol-2", "col-1", "col-2", "ecu-1", "ecu-2", "per-2", "ven-1", "bra-3:2026", "bra-3:2027", "bra-3:2028",
            "est-rs", "est-sc", "est-ce", "est-mg-3", "est-pe-2", "est-rn-2", "est-rj", "est-ma",
            "dnk-1", "aut-1", "che-1", "cze-1", "srb-1", "isr-1", "egy-1", "bel-1", "grc-1"};

    static final class Sorteio implements Executor {
        final Rng rng;

        Sorteio(long s) { rng = new Rng(s); }

        @Override
        public ResultadoPartida jogar(Torneio t, Partida p, boolean prorrogacao) {
            ResultadoPartida r = new ResultadoPartida();
            // o mais bem cotado (início da lista) é um pouco mais forte
            double fm = 1.5 - 0.6 * t.participantes.indexOf(p.mandante) / Math.max(1.0, t.participantes.size());
            double fv = 1.2 - 0.6 * t.participantes.indexOf(p.visitante) / Math.max(1.0, t.participantes.size());
            r.golsMandante = rng.poisson(fm);
            r.golsVisitante = rng.poisson(fv);
            return r;
        }

        @Override
        public int[] penaltis(Torneio t, Partida p) {
            return rng.chance(0.5) ? new int[]{5, 4} : new int[]{3, 4};
        }
    }

    public static void main(String[] args) {
        BancoMundo db = BancoMundo.carregar(LongRun.acharRaiz().resolve("dados").resolve("mundo.sqlite"));
        if (args.length > 0 && args[0].equals("tamanhos")) {
            tamanhos(db, args.length > 1 ? Integer.parseInt(args[1]) : 3);
            return;
        }
        if (args.length > 0 && args[0].equals("mundo")) {
            mundo(db);
            return;
        }
        String[] ids = args.length > 0 ? args : PADRAO;
        int problemas = 0;
        for (String arg : ids) {
            String[] p = arg.split(":");
            int ano = p.length > 1 ? Integer.parseInt(p[1]) : 2026;
            problemas += medir(db, p[0], ano, 7);
        }
        System.out.println(problemas == 0 ? "\nOK: nenhum problema." : "\nPROBLEMAS: " + problemas);
        if (problemas > 0) System.exit(1);
    }

    /** Torneio do formato real com clubes de mentira (participantes do formato ou os reais do banco). */
    public static Torneio montar(BancoMundo db, String id, int ano, long semente) {
        Db.FormatoLinha fl = db.formato(id, ano);
        if (fl == null) return null;
        Db.Competicao dc = db.competicoes.get(id);
        Torneio t = new Torneio();
        t.id = id;
        t.nome = dc == null ? id : dc.nome();
        t.ambito = dc == null ? "nacional" : dc.ambito();
        t.pais = dc == null ? null : dc.pais();
        t.uf = dc == null ? null : dc.uf();
        t.divisao = dc == null ? null : dc.divisao();
        t.ano = ano;
        t.semente = semente;
        t.formato = fl.formato();
        int n = fl.formato().participantes != null ? fl.formato().participantes : Math.max(8, db.participantesIniciais(id).size());
        for (int i = 0; i < n; i++) t.participantes.add(String.format("%s#%02d", id, i + 1));
        t.semanaInicio = ano * 52 + 2;
        t.semanaFim = ano * 52 + 48;
        t.planejar();
        return t;
    }

    static int medir(BancoMundo db, String id, int ano, long semente) {
        Torneio t = montar(db, id, ano, semente);
        System.out.println("\n=== " + id + " " + ano);
        if (t == null) {
            System.out.println("  sem formato");
            return 0;
        }
        t.concluir(new Sorteio(semente));
        int prob = 0;
        for (FaseExec f : t.fases) {
            System.out.printf("  fase %d %-45s %-15s clubes=%-3d datas=%d..%d%s%s%s%n", f.indice, f.nome, f.tipo, f.clubes.size(), f.dataInicial,
                    f.dataInicial + f.numDatas - 1, f.lateral ? "  LATERAL(origem " + f.origem + ")" : "", f.faixas ? "  FAIXAS" + f.tamanhosFaixas : "",
                    f.herdaPontos ? " herda pontos" : "");
            if (!f.concluida) {
                System.out.println("    !! fase não terminou");
                prob++;
            }
        }
        // ninguém joga duas vezes na mesma data
        for (int d = 0; d < t.totalDatas; d++) {
            Set<String> viu = new HashSet<>();
            for (Partida p : t.partidas) {
                if (p.data != d) continue;
                if (!viu.add(p.mandante) | !viu.add(p.visitante)) {
                    System.out.println("    !! clube com 2 jogos na data " + d + ": " + p.mandante + " x " + p.visitante);
                    prob++;
                }
            }
        }
        for (FaseExec f : t.fases) {
            if (!f.lateral || !f.iniciada || f.clubes.isEmpty()) continue;
            System.out.println("  tabela de " + f.nome + ":");
            if (f.mataMata()) {
                for (var c : f.confrontos) System.out.println("    " + c.a + " x " + c.b + " -> passa " + c.vencedor + ", perde " + c.perdedor);
            } else {
                int i = 1;
                for (LinhaTabela l : t.tabela(f.indice, 0)) System.out.printf("    %d. %-14s %2d pts %2d j%n", i++, l.clubeId, l.pontos, l.jogos);
            }
        }
        int reb = t.formato.rebaixados == null ? 0 : t.formato.rebaixados;
        List<String> cl = t.classificacao;
        List<String> caem = reb > 0 && reb < cl.size() ? new ArrayList<>(cl.subList(cl.size() - reb, cl.size())) : List.of();
        System.out.println("  campeão " + t.campeao + " · vice " + t.vice + " · " + cl.size() + " na classificação · rebaixados (" + reb + "): " + caem);
        if (!t.encerrado || t.campeao == null) {
            System.out.println("    !! não encerrou");
            prob++;
        }
        if (cl.size() != t.participantes.size() || new HashSet<>(cl).size() != cl.size()) {
            System.out.println("    !! classificação incompleta ou repetida");
            prob++;
        }
        for (FaseExec f : t.fases) {
            if (!f.lateral || !f.iniciada || f.clubes.size() < 2) continue;
            int daLateral = 0;
            for (String c : caem) if (f.clubes.contains(c)) daLateral++;
            System.out.println("  rebaixados que saíram da fase lateral: " + daLateral + " de " + caem.size());
            if (f.clubes.contains(t.campeao)) {
                System.out.println("    !! campeão na fase lateral");
                prob++;
            }
        }
        for (String a : t.avisos) System.out.println("  aviso: " + a);
        return prob;
    }

    /**
     * Mundo de verdade: joga a temporada 2026 inteira e mostra, nos estaduais com fase lateral, quem caiu e
     * se os rebaixados saíram da competição de 2027 (MontadorTemporada usa a classificação final).
     */
    static void mundo(BancoMundo db) {
        br.futebas.mundo.Simulador s = br.futebas.mundo.Simulador.novo(db, 2027, null, null);
        String[] ids = {"est-rs", "est-sc", "est-ce", "est-rj", "est-ma", "bra-3", "ecu-1", "ecu-2"};
        java.util.Map<String, Torneio> de2026 = new java.util.LinkedHashMap<>(), de2027 = new java.util.LinkedHashMap<>();
        for (int k = 0; k < 120 && de2027.size() < ids.length; k++) {
            s.avancarSemana();
            for (List<Torneio> l : List.of(s.m.torneios, s.m.torneiosAnteriores))
                for (Torneio t : l) for (String id : ids) if (t.id.equals(id)) (t.ano == 2026 ? de2026 : t.ano == 2027 ? de2027 : new java.util.HashMap<String, Torneio>()).put(id, t);
        }
        for (String id : ids) {
            Torneio t = de2026.get(id), n = de2027.get(id);
            System.out.println("\n=== " + id + " (mundo)");
            if (t == null) { System.out.println("  sem 2026"); continue; }
            for (FaseExec f : t.fases) if (f.lateral) {
                System.out.println("  " + f.nome + " jogada=" + f.concluida + " clubes=" + f.clubes.size());
                for (LinhaTabela l : f.mataMata() ? List.<LinhaTabela>of() : t.tabela(f.indice, 0))
                    System.out.printf("    %-22s %2d pts%n", s.m.nomeParticipante(l.clubeId), l.pontos);
                for (var c : f.confrontos) System.out.println("    " + s.m.nomeParticipante(c.a) + " x " + s.m.nomeParticipante(c.b) + " -> perde " + s.m.nomeParticipante(c.perdedor));
            }
            int reb = t.formato.rebaixados == null ? 0 : t.formato.rebaixados;
            List<String> caem = reb > 0 ? t.classificacao.subList(t.classificacao.size() - reb, t.classificacao.size()) : List.of();
            List<String> nomes = new ArrayList<>();
            for (String c : caem) nomes.add(s.m.nomeParticipante(c) + (n != null && n.participantes.contains(c) ? " (AINDA EM 2027!)" : ""));
            System.out.println("  campeão " + s.m.nomeParticipante(t.campeao) + " · encerrado=" + t.encerrado + " · rebaixados: " + nomes
                    + (n == null ? " · (2027 ainda não montado)" : ""));
        }
    }

    /**
     * Ligas grandes divididas em grupos: joga {@code anos} temporadas e mostra, por ano, quantos clubes cada
     * divisão tem, quantos grupos, o máximo de jogos de liga por clube e quantos subiram/caíram (os tamanhos
     * têm de ficar estáveis).
     */
    static void tamanhos(BancoMundo db, int anos) {
        br.futebas.mundo.Simulador s = br.futebas.mundo.Simulador.novo(db, 2027, null, null);
        String[] paises = {"DEU", "FRA", "TUR", "RUS", "ARG", "POL", "PRT", "AUT", "ITA", "GRC", "ESP", "NLD", "CHE", "USA", "MAR"};
        java.util.Map<String, String> linhas = new java.util.TreeMap<>();
        java.util.Set<String> vistos = new HashSet<>();
        int ano0 = s.m.ano;
        while (s.m.ano < ano0 + anos) {
            s.avancarSemana();
            for (List<Torneio> l : List.of(s.m.torneios, s.m.torneiosAnteriores)) for (Torneio t : l) {
                if (!"nacional".equals(t.ambito) || t.pais == null || !java.util.Arrays.asList(paises).contains(t.pais)) continue;
                String chave = t.id + "@" + t.ano;
                if (!t.encerrado || !vistos.add(chave)) continue;
                java.util.Map<String, Integer> n = new java.util.HashMap<>();
                for (Partida p : t.partidas) if (!t.fases.get(p.fase).mataMata()) { n.merge(p.mandante, 1, Integer::sum); n.merge(p.visitante, 1, Integer::sum); }
                int mx = n.values().stream().max(Integer::compare).orElse(0);
                int g = t.fases.isEmpty() ? 0 : t.fases.get(0).numGrupos;
                linhas.merge(t.id, String.format(" %d: %2d clubes, %d grupo(s), %2d jogos", t.ano, t.participantes.size(), g, mx), (a, b) -> a + " |" + b);
            }
        }
        for (var e : linhas.entrySet()) System.out.printf("%-8s%s%n", e.getKey(), e.getValue());
    }

    private MedirRebaixamento() {}
}
