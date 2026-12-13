package br.futebas.dados;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Nome legível de uma competição. O banco tem 20 ligas sem nome (o nome gravado é o próprio id,
 * "zaf-1") e ~270 divisões com o nome do mod do Brasfoot no masculino errado ("1º Divisão").
 * Aplicado na leitura do banco ({@link BancoMundo}) e na tela (saves antigos guardam o nome velho).
 * A mesma lista está em {@code coleta/montar_banco.py} (NOMES_COMP) para a próxima montagem.
 */
public final class NomesCompeticao {
    private NomesCompeticao() {}

    /** Nomes reais das ligas que o banco deixou sem nome (temporada 2025/26). */
    static final Map<String, String> CONHECIDOS = Map.ofEntries(
            Map.entry("bel-2", "Challenger Pro League"), Map.entry("bgr-1", "efbet Liga"),
            Map.entry("bih-1", "Premijer Liga BiH"), Map.entry("cyp-1", "Cyprus League"),
            Map.entry("dza-1", "Ligue 1 Mobilis"), Map.entry("fin-1", "Veikkausliiga"),
            Map.entry("geo-1", "Erovnuli Liga"), Map.entry("hun-1", "NB I"),
            Map.entry("ind-1", "Indian Super League"), Map.entry("irl-1", "League of Ireland Premier Division"),
            Map.entry("isl-1", "Besta deild karla"), Map.entry("kaz-1", "Kazakhstan Premier League"),
            Map.entry("sau-2", "Saudi First Division"), Map.entry("sco-2", "Scottish Championship"),
            Map.entry("svk-1", "Niké liga"), Map.entry("svn-1", "Prva Liga"),
            Map.entry("tun-1", "Ligue Professionnelle 1"), Map.entry("tur-2", "TFF 1. Lig"),
            Map.entry("usa-2", "USL Championship"), Map.entry("zaf-1", "Premier Soccer League"));

    private static final String[] ORDINAIS = {null, "Primeira", "Segunda", "Terceira", "Quarta", "Quinta", "Sexta", "Sétima", "Oitava"};
    private static final Pattern NUMERAL = Pattern.compile("^(\\d+)\\s*[ºª°o]\\s*(Divis[aã]o)", Pattern.CASE_INSENSITIVE);
    private static final Pattern ID = Pattern.compile("^[a-z]{2,4}-[0-9a-z-]+$");

    /** "Primeira", "Segunda"... (feminino: divisão); acima de 8, "9ª". */
    public static String ordinal(int n) {
        return n > 0 && n < ORDINAIS.length ? ORDINAIS[n] : n + "ª";
    }

    /**
     * O nome certo: o do banco quando é um nome; o real quando o banco só tem o id; "Primeira
     * Divisão" no lugar de "1º Divisão"; sem nome nenhum, "Primeira Divisão" pela divisão. Nunca o id.
     */
    public static String corrigir(String id, String nome, Integer divisao) {
        String n = nome == null ? "" : nome.trim();
        if (n.isEmpty() || n.equals(id) || ID.matcher(n).matches()) {
            String k = id == null ? null : CONHECIDOS.get(id);
            if (k != null) return k;
            Integer d = divisao;
            if (d == null && id != null) {
                Matcher m = Pattern.compile("-(\\d+)$").matcher(id);
                if (m.find()) d = Integer.parseInt(m.group(1));
            }
            return d != null ? ordinal(d) + " Divisão" : "Liga";
        }
        Matcher m = NUMERAL.matcher(n);
        if (m.find()) n = ordinal(Integer.parseInt(m.group(1))) + " Divisão" + n.substring(m.end());
        return n;
    }
}
