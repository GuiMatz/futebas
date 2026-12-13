package br.futebas.mundo;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;

/**
 * Nome de exibição (pt-BR) das características dos jogadores.
 * No banco elas ficam como códigos sem acento ("saida_do_gol"); na tela, sempre use {@link #nome(String)}.
 */
public final class Caracteristica {
    private Caracteristica() {}

    private static final Map<String, String> NOMES = Map.ofEntries(
            Map.entry("finalizacao", "Finalização"),
            Map.entry("velocidade", "Velocidade"),
            Map.entry("marcacao", "Marcação"),
            Map.entry("desarme", "Desarme"),
            Map.entry("passe", "Passe"),
            Map.entry("cabeceio", "Cabeceio"),
            Map.entry("drible", "Drible"),
            Map.entry("cruzamento", "Cruzamento"),
            Map.entry("resistencia", "Resistência"),
            Map.entry("armacao", "Armação"),
            Map.entry("colocacao", "Colocação"),
            Map.entry("saida_do_gol", "Saída do gol"),
            Map.entry("reflexo", "Reflexo"),
            Map.entry("defesa_de_penalti", "Defesa de pênalti"),
            Map.entry("lancamento", "Lançamento"),
            Map.entry("chute_de_longe", "Chute de longe"),
            Map.entry("cobranca_de_falta", "Cobrança de falta"),
            Map.entry("lideranca", "Liderança"),
            Map.entry("forca_fisica", "Força física"),
            Map.entry("posicionamento", "Posicionamento"),
            Map.entry("visao_de_jogo", "Visão de jogo"),
            Map.entry("penalti", "Pênalti"));

    /** "saida_do_gol" → "Saída do gol". Códigos desconhecidos viram texto legível (sem sublinhado, inicial maiúscula). */
    public static String nome(String codigo) {
        if (codigo == null || codigo.isBlank()) return "";
        String chave = Normalizer.normalize(codigo.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        String n = NOMES.get(chave);
        if (n != null) return n;
        String t = codigo.trim().replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    /**
     * As características do jogador para a tela (pedido do dono, 20/11: "alguns jogadores n tem
     * caracteristicas"): as do banco quando existem; senão, as 2 que mais se destacam nos atributos
     * dele, entre os que pesam na posição. Vale para os reais sem dado e para os criados pelo jogo
     * (base, peneira, Sub-20). Goleiro: 2 de reflexo, colocação, saída do gol e defesa de pênalti,
     * fixas pelo id.
     */
    public static java.util.List<String> doJogador(Jogador j, java.util.List<String> doBanco) {
        if (doBanco != null && !doBanco.isEmpty()) return doBanco;
        if (j.caracteristicas != null && !j.caracteristicas.isEmpty()) return j.caracteristicas;
        if (j.posicao == Posicao.GOL) {
            String[] g = {"reflexo", "colocacao", "saida_do_gol", "defesa_de_penalti"};
            int a = Math.floorMod(j.id * 31 + 7, 4), b = (a + 1 + Math.floorMod(j.id, 3)) % 4;
            return java.util.List.of(g[a], g[b]);
        }
        boolean defensor = j.posicao == Posicao.ZAG || j.posicao == Posicao.VOL;
        boolean lateral = j.posicao == Posicao.LD || j.posicao == Posicao.LE;
        boolean ponta = j.posicao == Posicao.PE || j.posicao == Posicao.PD;
        // índice do atributo (Posicao.ATRIBUTOS) → código da característica, conforme a posição
        String[] cod = {null, "velocidade", lateral ? "cruzamento" : defensor ? "lancamento" : "passe",
                defensor ? "visao_de_jogo" : "armacao", j.posicao == Posicao.ZAG ? "marcacao" : "desarme",
                ponta || j.posicao == Posicao.CA ? "finalizacao" : "chute_de_longe", ponta || lateral ? "drible" : j.posicao == Posicao.ZAG ? "cabeceio" : "drible"};
        double[] p = j.posicao.pesosAtributos();
        Integer[] ord = {1, 2, 3, 4, 5, 6};
        java.util.Arrays.sort(ord, (x, y) -> Double.compare(nota(j, p, y), nota(j, p, x)));
        java.util.List<String> l = new java.util.ArrayList<>(2);
        for (int k : ord) if (p[k] > 0 && l.size() < 2 && !l.contains(cod[k])) l.add(cod[k]);
        return l;
    }

    /**
     * As características do jogador como máscara de bits do motor de partida ({@code Escalado.T_*}),
     * as mesmas que a ficha mostra ({@link #doJogador}): as do banco ou, sem elas, as 2 que mais se
     * destacam nos atributos. Sem listas nem ordenação (o motor monta 36 escalados por jogo).
     */
    public static int mascara(Jogador j) {
        int m = 0;
        if (j.caracteristicas != null && !j.caracteristicas.isEmpty()) {
            for (String c : j.caracteristicas) m |= bit(c);
            return m;
        }
        if (j.posicao == Posicao.GOL) {
            String[] g = {"reflexo", "colocacao", "saida_do_gol", "defesa_de_penalti"};
            int a = Math.floorMod(j.id * 31 + 7, 4), b = (a + 1 + Math.floorMod(j.id, 3)) % 4;
            return bit(g[a]) | bit(g[b]);
        }
        boolean defensor = j.posicao == Posicao.ZAG || j.posicao == Posicao.VOL;
        boolean lateral = j.posicao == Posicao.LD || j.posicao == Posicao.LE;
        boolean ponta = j.posicao == Posicao.PE || j.posicao == Posicao.PD;
        String[] cod = {null, "velocidade", lateral ? "cruzamento" : defensor ? "lancamento" : "passe",
                defensor ? "visao_de_jogo" : "armacao", j.posicao == Posicao.ZAG ? "marcacao" : "desarme",
                ponta || j.posicao == Posicao.CA ? "finalizacao" : "chute_de_longe", ponta || lateral ? "drible" : j.posicao == Posicao.ZAG ? "cabeceio" : "drible"};
        double[] p = j.posicao.pesosAtributos();
        // a 1ª e a 2ª de maior destaque (empate: a de menor índice, como a ordenação estável de doJogador)
        int k1 = -1;
        for (int k = 1; k <= 6; k++) if (p[k] > 0 && (k1 < 0 || nota(j, p, k) > nota(j, p, k1))) k1 = k;
        if (k1 < 0) return 0;
        int k2 = -1;
        for (int k = 1; k <= 6; k++)
            if (k != k1 && p[k] > 0 && !cod[k].equals(cod[k1]) && (k2 < 0 || nota(j, p, k) > nota(j, p, k2))) k2 = k;
        m = bit(cod[k1]);
        if (k2 >= 0) m |= bit(cod[k2]);
        return m;
    }

    /** O bit do motor ({@code Escalado.T_*}) de uma característica (0 = não muda nada na partida). */
    static int bit(String c) {
        if (c == null) return 0;
        return switch (c) {
            case "finalizacao" -> br.futebas.partida.Escalado.T_FINALIZACAO;
            case "cabeceio" -> br.futebas.partida.Escalado.T_CABECEIO;
            case "velocidade" -> br.futebas.partida.Escalado.T_VELOCIDADE;
            case "drible" -> br.futebas.partida.Escalado.T_DRIBLE;
            case "passe", "armacao", "visao_de_jogo", "lancamento" -> br.futebas.partida.Escalado.T_PASSE;
            case "cruzamento" -> br.futebas.partida.Escalado.T_CRUZAMENTO;
            case "resistencia" -> br.futebas.partida.Escalado.T_RESISTENCIA;
            case "chute_de_longe" -> br.futebas.partida.Escalado.T_CHUTE_LONGE;
            case "cobranca_de_falta" -> br.futebas.partida.Escalado.T_FALTA;
            case "penalti" -> br.futebas.partida.Escalado.T_PENALTI;
            case "reflexo" -> br.futebas.partida.Escalado.T_REFLEXO;
            case "colocacao" -> br.futebas.partida.Escalado.T_COLOCACAO;
            case "saida_do_gol" -> br.futebas.partida.Escalado.T_SAIDA_GOL;
            case "defesa_de_penalti" -> br.futebas.partida.Escalado.T_DEFESA_PENALTI;
            default -> 0;
        };
    }

    /** Destaque do atributo: o valor, com um empurrão leve para o que mais pesa na posição. */
    private static double nota(Jogador j, double[] p, int i) {
        return j.atributos[i] + 6 * p[i];
    }
}
