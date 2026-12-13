package br.futebas.dados;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Tudo o que o jogo lê do banco mestre (contrato v2, docs/arquitetura-v2.md), carregado de uma
 * vez (somente leitura, via JDBC). Tabelas ou colunas ausentes viram listas vazias: o banco é
 * construído em paralelo e pode estar incompleto. Jogadores {@code origem='real'} sem nenhuma
 * linha em {@code jogador_fontes} são descartados na leitura (todo jogador real tem fonte).
 */
public final class BancoMundo {
    private static final Gson GSON = new Gson();

    public final Path caminho;
    public int versaoEsquema;
    public final Map<Integer, Db.Fonte> fontes = new TreeMap<>();
    public final Map<String, Db.Pais> paises = new LinkedHashMap<>();
    public final Map<String, Db.Clube> clubes = new LinkedHashMap<>();
    public final Map<Integer, Db.Jogador> jogadores = new TreeMap<>();
    /** Jogadores reais lidos sem fonte (descartados). Só para relatório. */
    public int jogadoresSemFonte;
    public final List<Db.LigaClube> ligasClubes = new ArrayList<>();
    public final List<Db.TabelaInicial> tabelasIniciais = new ArrayList<>();
    public final Map<String, Db.Competicao> competicoes = new LinkedHashMap<>();
    public final Map<String, List<Db.FormatoLinha>> formatos = new LinkedHashMap<>();
    public final List<Db.CalendarioLinha> calendarios = new ArrayList<>();
    public final List<Db.Regra> regras = new ArrayList<>();
    public final Map<String, Db.Selecao> selecoes = new LinkedHashMap<>();
    public final Map<String, Db.KingsLiga> kingsLigas = new LinkedHashMap<>();
    public final Map<String, Db.KingsTime> kingsTimes = new LinkedHashMap<>();
    public final List<Db.KingsElenco> kingsElencos = new ArrayList<>();
    public final List<Db.Nome> nomes = new ArrayList<>();
    public final List<Db.Tecnico> tecnicos = new ArrayList<>();
    public final Map<String, String> meta = new TreeMap<>();
    /** Avisos de leitura (JSON inválido etc.). */
    public final List<String> avisos = new ArrayList<>();

    private final Map<String, List<String>> participantesIdx = new HashMap<>();

    private BancoMundo(Path caminho) {
        this.caminho = caminho;
    }

    public static BancoMundo carregar(Path caminho) {
        if (!Files.exists(caminho)) throw new IllegalArgumentException("Banco não encontrado: " + caminho);
        BancoMundo b = new BancoMundo(caminho);
        String url = "jdbc:sqlite:file:" + caminho.toAbsolutePath().toString().replace('\\', '/') + "?mode=ro";
        try (Connection c = DriverManager.getConnection(url)) {
            b.ler(c);
        } catch (SQLException e) {
            throw new IllegalStateException("Erro ao ler o banco " + caminho + ": " + e.getMessage(), e);
        }
        return b;
    }

    /** Versão do esquema gravada no arquivo, sem carregar o resto (0 se não der para ler). */
    public static int versaoDoArquivo(Path caminho) {
        if (!Files.exists(caminho)) return 0;
        String url = "jdbc:sqlite:file:" + caminho.toAbsolutePath().toString().replace('\\', '/') + "?mode=ro";
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT valor FROM meta WHERE chave='versao_esquema'")) {
            return r.next() ? Integer.parseInt(r.getString(1).trim()) : 0;
        } catch (SQLException | RuntimeException e) {
            return 0;
        }
    }

    /** Camada histórica (tabelas grandes): lida só quando alguém pede; tabelas ausentes = listas vazias. */
    public static final class Historico {
        public final List<Db.Carreira> carreira = new ArrayList<>();
        public final Map<Integer, Db.Lenda> lendas = new LinkedHashMap<>();
        public final List<Db.OnzeHistorico> onze = new ArrayList<>();
        public final List<Db.CampeaoHistorico> campeoes = new ArrayList<>();
        public final Map<Integer, List<Db.Carreira>> porJogador = new HashMap<>(), porLenda = new HashMap<>();

        void indexar() {
            for (Db.Carreira c : carreira) {
                if (c.jogadorId() != null) porJogador.computeIfAbsent(c.jogadorId(), k -> new ArrayList<>()).add(c);
                if (c.lendaId() != null) porLenda.computeIfAbsent(c.lendaId(), k -> new ArrayList<>()).add(c);
            }
        }
    }

    private transient Historico historico;
    /** Banco de onde esta cópia saiu (Editor): a camada histórica é a dele, lida uma vez só. */
    private transient BancoMundo origem;

    /**
     * Cópia em memória (Editor): mapas e listas novos com as mesmas linhas (imutáveis), para a
     * edição trocar clubes, jogadores, competições, formatos e participantes sem mexer no original.
     */
    public BancoMundo copia() {
        BancoMundo b = new BancoMundo(caminho);
        b.origem = origem != null ? origem : this;
        b.versaoEsquema = versaoEsquema;
        b.jogadoresSemFonte = jogadoresSemFonte;
        b.fontes.putAll(fontes);
        b.paises.putAll(paises);
        b.clubes.putAll(clubes);
        b.jogadores.putAll(jogadores);
        b.ligasClubes.addAll(ligasClubes);
        b.tabelasIniciais.addAll(tabelasIniciais);
        b.competicoes.putAll(competicoes);
        for (Map.Entry<String, List<Db.FormatoLinha>> e : formatos.entrySet()) b.formatos.put(e.getKey(), new ArrayList<>(e.getValue()));
        b.calendarios.addAll(calendarios);
        b.regras.addAll(regras);
        b.selecoes.putAll(selecoes);
        b.kingsLigas.putAll(kingsLigas);
        b.kingsTimes.putAll(kingsTimes);
        b.kingsElencos.addAll(kingsElencos);
        b.nomes.addAll(nomes);
        b.tecnicos.addAll(tecnicos);
        b.meta.putAll(meta);
        b.avisos.addAll(avisos);
        for (Map.Entry<String, List<String>> e : participantesIdx.entrySet()) b.participantesIdx.put(e.getKey(), new ArrayList<>(e.getValue()));
        return b;
    }

    /** Troca os participantes iniciais de uma competição (Editor); lista vazia = ninguém. */
    public void definirParticipantes(String competicaoId, String temporada, List<String> clubes) {
        ligasClubes.removeIf(l -> competicaoId.equals(l.competicaoId()));
        List<String> idx = new ArrayList<>();
        for (String id : clubes) {
            if (idx.contains(id)) continue;
            idx.add(id);
            ligasClubes.add(new Db.LigaClube(competicaoId, temporada, id));
        }
        if (idx.isEmpty()) participantesIdx.remove(competicaoId);
        else participantesIdx.put(competicaoId, idx);
    }

    /** Carreiras, lendas, onze histórico e campeões reais (carregados na primeira chamada). */
    public synchronized Historico historico() {
        if (origem != null) return origem.historico();
        if (historico != null) return historico;
        Historico h = new Historico();
        if (caminho != null && Files.exists(caminho)) {
        String url = "jdbc:sqlite:file:" + caminho.toAbsolutePath().toString().replace('\\', '/') + "?mode=ro";
            try (Connection c = DriverManager.getConnection(url)) {
                Set<String> tabelas = new HashSet<>();
                try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT name FROM sqlite_master WHERE type='table'")) {
                    while (r.next()) tabelas.add(r.getString(1));
                }
                if (tabelas.contains("carreira")) consulta(c, "SELECT * FROM carreira ORDER BY ano_inicio", r -> h.carreira.add(new Db.Carreira(
                        r.iN("jogador_id"), r.iN("lenda_id"), r.s("clube_id"), r.s("clube_nome"), r.s("clube_pais"), r.iN("ano_inicio"),
                        r.iN("ano_fim"), Integer.valueOf(1).equals(r.iN("emprestimo")), r.iN("jogos"), r.iN("gols"), r.iN("fonte_id"))));
                if (tabelas.contains("lendas")) consulta(c, "SELECT * FROM lendas ORDER BY id", r -> h.lendas.put(r.i("id"), new Db.Lenda(r.i("id"),
                        r.s("nome"), r.s("nome_conhecido"), r.s("nascimento"), r.s("falecimento"), r.s("pais"), r.s("posicao"), r.iN("forca_auge"),
                        r.dN("fama"), r.s("foto_png"), r.s("wikidata"), r.s("resumo"), r.iN("fonte_id"))));
                if (tabelas.contains("onze_historico")) consulta(c, "SELECT * FROM onze_historico ORDER BY clube_id, ordem", r -> h.onze.add(
                        new Db.OnzeHistorico(r.s("clube_id"), r.s("posicao_slot"), r.iN("ordem"), r.iN("lenda_id"), r.iN("jogador_id"), r.s("criterio"))));
                if (tabelas.contains("campeoes_historicos")) consulta(c, "SELECT * FROM campeoes_historicos ORDER BY competicao_id, temporada", r -> h.campeoes.add(
                        new Db.CampeaoHistorico(r.s("competicao_id"), r.s("temporada"), r.s("campeao_clube_id"), r.s("campeao_nome"),
                                r.s("vice_clube_id"), r.s("vice_nome"), r.iN("fonte_id"))));
            } catch (SQLException e) {
                avisos.add("Camada histórica não lida: " + e.getMessage());
            }
        }
        h.indexar();
        historico = h;
        return h;
    }

    private void ler(Connection c) throws SQLException {
        Set<String> tabelas = new HashSet<>();
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT name FROM sqlite_master WHERE type='table'")) {
            while (r.next()) tabelas.add(r.getString(1));
        }
        if (tabelas.contains("meta")) consulta(c, "SELECT * FROM meta", r -> meta.put(r.s("chave"), r.s("valor")));
        try {
            versaoEsquema = Integer.parseInt(meta.getOrDefault("versao_esquema", "0").trim());
        } catch (NumberFormatException e) {
            versaoEsquema = 0;
        }
        if (versaoEsquema != 0 && versaoEsquema < Esquema.VERSAO) {
            throw new IllegalStateException("O banco " + caminho + " está no esquema v" + versaoEsquema
                    + "; o FUTÉBAS precisa do esquema v" + Esquema.VERSAO + " (docs/arquitetura-v2.md).");
        }
        if (tabelas.contains("fontes")) {
            consulta(c, "SELECT * FROM fontes", r -> fontes.put(r.i("id"), new Db.Fonte(r.i("id"), r.s("url"), r.s("tipo"),
                    r.s("titulo"), r.s("acessado_em"), r.iN("confiabilidade"))));
        }
        if (tabelas.contains("paises")) {
            consulta(c, "SELECT * FROM paises ORDER BY id", r -> paises.put(r.s("id"), new Db.Pais(r.s("id"), r.s("nome"),
                    r.s("confederacao"), r.s("calendario") == null ? "ano" : r.s("calendario"), r.s("bandeira_png"),
                    r.iN("ranking_fifa"), r.s("cor1"), r.s("cor2"))));
        }
        if (tabelas.contains("clubes")) {
            consulta(c, "SELECT * FROM clubes ORDER BY id", r -> clubes.put(r.s("id"), new Db.Clube(r.s("id"), r.s("nome"),
                    r.s("nome_completo"), r.s("sigla"), r.s("cidade"), r.s("uf"), r.s("pais") == null ? "BRA" : r.s("pais"),
                    r.s("fundacao"), r.s("cor1"), r.s("cor2"), r.s("estadio"), r.iN("capacidade"), r.dN("reputacao"),
                    r.dN("torcida"), r.lN("orcamento_ref"), r.s("escudo_png"), lista(r.s("rival_ids")))));
        }
        Map<Integer, Integer> numFontes = new HashMap<>();
        if (tabelas.contains("jogador_fontes")) {
            consulta(c, "SELECT jogador_id, COUNT(*) AS n FROM jogador_fontes GROUP BY jogador_id",
                    r -> numFontes.put(r.i("jogador_id"), r.i("n")));
        }
        if (tabelas.contains("jogadores")) {
            consulta(c, "SELECT * FROM jogadores ORDER BY id", r -> {
                int id = r.i("id");
                String origem = r.s("origem") == null ? "real" : r.s("origem").toLowerCase(java.util.Locale.ROOT);
                int n = numFontes.getOrDefault(id, 0);
                if ("real".equals(origem) && n == 0) {
                    jogadoresSemFonte++;
                    return;
                }
                String pos = r.s("posicao");
                String nome = r.s("nome");
                String conhecido = r.s("nome_conhecido");
                if (nome == null || nome.isBlank()) nome = conhecido;
                if (nome == null || nome.isBlank()) return;
                Integer forca = r.iN("forca"), pot = r.iN("potencial");
                int f = forca == null ? 50 : Math.max(1, Math.min(99, forca));
                int p = pot == null ? f : Math.max(f, Math.min(99, pot));
                jogadores.put(id, new Db.Jogador(id, nome, conhecido, r.s("nascimento"), r.s("pais") == null ? "BRA" : r.s("pais"),
                        r.s("pais2"), pos == null ? "MC" : pos, lista(r.s("posicoes_sec")), r.s("pe"), r.iN("altura"),
                        r.s("clube_id"), r.s("emprestado_de"), r.s("contrato_ate"), r.iN("camisa"), r.lN("valor_mercado"),
                        f, p, atributos(r.s("atributos")), lista(r.s("caracteristicas")), origem, r.s("foto_png"), n));
            });
        }
        if (tabelas.contains("ligas_clubes")) {
            consulta(c, "SELECT * FROM ligas_clubes ORDER BY competicao_id, temporada, clube_id", r -> {
                Db.LigaClube l = new Db.LigaClube(r.s("competicao_id"), r.s("temporada"), r.s("clube_id"));
                ligasClubes.add(l);
                participantesIdx.computeIfAbsent(l.competicaoId(), k -> new ArrayList<>()).add(l.clubeId());
            });
        }
        if (tabelas.contains("tabelas_iniciais")) {
            consulta(c, "SELECT * FROM tabelas_iniciais", r -> tabelasIniciais.add(new Db.TabelaInicial(r.s("competicao_id"),
                    r.s("temporada"), r.s("fase"), r.s("grupo"), r.s("clube_id"), r.i("j"), r.i("v"), r.i("e"), r.i("d"),
                    r.i("gp"), r.i("gc"), r.i("pts"))));
        }
        if (tabelas.contains("competicoes")) {
            consulta(c, "SELECT * FROM competicoes ORDER BY id", r -> competicoes.put(r.s("id"), new Db.Competicao(r.s("id"),
                    NomesCompeticao.corrigir(r.s("id"), r.s("nome"), r.iN("divisao")), r.s("ambito"), r.s("pais"), r.s("uf"), r.s("confederacao"), r.iN("divisao"),
                    r.s("calendario"), r.s("logo_png"))));
        }
        if (tabelas.contains("formatos")) {
            consulta(c, "SELECT * FROM formatos ORDER BY competicao_id, valido_de", r -> {
                Formato f;
                try {
                    f = GSON.fromJson(r.s("formato"), Formato.class);
                } catch (JsonParseException e) {
                    avisos.add("Formato inválido em " + r.s("competicao_id") + " (" + r.i("valido_de") + "): " + e.getMessage());
                    return;
                }
                if (f == null) return;
                formatos.computeIfAbsent(r.s("competicao_id"), k -> new ArrayList<>())
                        .add(new Db.FormatoLinha(r.s("competicao_id"), r.i("valido_de"), r.iN("valido_ate"), f, r.s("fontes")));
            });
        }
        if (tabelas.contains("calendarios")) {
            consulta(c, "SELECT * FROM calendarios ORDER BY competicao_id, temporada", r -> calendarios.add(new Db.CalendarioLinha(
                    r.s("pais"), r.s("competicao_id"), r.s("temporada"), r.s("de"), r.s("ate"))));
        }
        if (tabelas.contains("regras")) {
            consulta(c, "SELECT * FROM regras ORDER BY valido_de", r -> regras.add(new Db.Regra(r.s("regra"), r.s("valor"),
                    r.s("valido_de"), r.s("ambito") == null ? "mundo" : r.s("ambito"), r.s("fonte"))));
        }
        if (tabelas.contains("selecoes")) {
            consulta(c, "SELECT * FROM selecoes ORDER BY pais", r -> {
                Integer cl = r.iN("classificada_copa_2026");
                selecoes.put(r.s("pais"), new Db.Selecao(r.s("pais"), r.s("tecnico"), r.iN("ranking_fifa"),
                        cl != null && cl != 0, r.s("grupo_copa_2026")));
            });
        }
        if (tabelas.contains("kings_ligas")) {
            consulta(c, "SELECT * FROM kings_ligas ORDER BY inicio, id", r -> kingsLigas.put(r.s("id"), new Db.KingsLiga(r.s("id"),
                    r.s("nome"), r.s("pais"), r.s("inicio"), r.s("regras"), r.s("draft"), r.s("fontes"), r.s("logo_png"))));
        }
        if (tabelas.contains("kings_times")) {
            consulta(c, "SELECT * FROM kings_times ORDER BY liga_id, id", r -> kingsTimes.put(r.s("id"), new Db.KingsTime(r.s("id"),
                    r.s("liga_id"), r.s("nome"), r.s("presidente"), r.s("escudo_png"), r.s("cor1"), r.s("cor2"), r.s("fonte"))));
        }
        if (tabelas.contains("kings_elencos")) {
            consulta(c, "SELECT * FROM kings_elencos ORDER BY time_id, temporada, nome_fonte", r -> kingsElencos.add(
                    new Db.KingsElenco(r.s("time_id"), r.s("temporada"), r.iN("jogador_id"), r.s("nome_fonte"), r.s("tipo"), r.s("fonte"))));
        }
        if (tabelas.contains("tecnicos")) {
            consulta(c, "SELECT * FROM tecnicos ORDER BY id", r -> tecnicos.add(new Db.Tecnico(r.i("id"), r.s("nome"), r.s("pais"),
                    r.s("clube_id"), r.s("selecao"), r.s("origem"), r.iN("fonte_id"))));
        }
        if (tabelas.contains("nomes_gerados")) {
            consulta(c, "SELECT * FROM nomes_gerados ORDER BY pais, tipo, nome", r -> nomes.add(
                    new Db.Nome(r.s("pais"), r.s("tipo"), r.s("nome"), r.iN("freq") == null ? 1 : r.i("freq"))));
        }
    }

    // ---------------------------------------------------------------- consultas úteis

    public Db.FormatoLinha formato(String competicaoId, int ano) {
        List<Db.FormatoLinha> l = formatos.get(competicaoId);
        if (l == null) return null;
        Db.FormatoLinha achado = null;
        for (Db.FormatoLinha f : l) if (f.valeEm(ano)) achado = f;
        if (achado == null && !l.isEmpty()) {
            // depois do último formato pesquisado, vale o mais recente
            Db.FormatoLinha ult = l.get(l.size() - 1);
            if (ult.validoDe() <= ano) achado = ult;
        }
        return achado;
    }

    /** Participantes reais da temporada inicial (ligas_clubes), na ordem do banco. */
    public List<String> participantesIniciais(String competicaoId) {
        return participantesIdx.getOrDefault(competicaoId, Collections.emptyList());
    }

    /** Tabela real de 1/jan/2026 da competição (vazia se o banco não tem). */
    public List<Db.TabelaInicial> tabelaInicial(String competicaoId) {
        List<Db.TabelaInicial> l = new ArrayList<>();
        for (Db.TabelaInicial t : tabelasIniciais) if (t.competicaoId().equals(competicaoId)) l.add(t);
        return l;
    }

    /** Linha de calendário mais recente da competição com temporada que começa até {@code anoInicio}. */
    public Db.CalendarioLinha calendario(String competicaoId, int anoInicio) {
        Db.CalendarioLinha achado = null;
        int melhor = Integer.MIN_VALUE;
        for (Db.CalendarioLinha c : calendarios) {
            if (c.competicaoId() == null || !c.competicaoId().equals(competicaoId)) continue;
            int a = Db.ano(c.de() != null ? c.de() : c.temporada(), Integer.MIN_VALUE);
            if (a <= anoInicio && a > melhor) {
                melhor = a;
                achado = c;
            }
        }
        if (achado == null) {
            for (Db.CalendarioLinha c : calendarios) if (competicaoId.equals(c.competicaoId())) return c;
        }
        return achado;
    }

    public Db.Pais pais(String id) {
        return id == null ? null : paises.get(id);
    }

    // ---------------------------------------------------------------- utilidades

    private interface Leitor {
        void ler(Linha r) throws SQLException;
    }

    private static void consulta(Connection c, String sql, Leitor leitor) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            Linha l = new Linha(rs);
            while (rs.next()) leitor.ler(l);
        }
    }

    private static final class Linha {
        final ResultSet rs;
        final Set<String> colunas = new HashSet<>();

        Linha(ResultSet rs) throws SQLException {
            this.rs = rs;
            ResultSetMetaData md = rs.getMetaData();
            for (int i = 1; i <= md.getColumnCount(); i++) colunas.add(md.getColumnLabel(i).toLowerCase());
        }

        String s(String col) throws SQLException {
            if (!colunas.contains(col)) return null;
            Object o = rs.getObject(col);
            return o == null ? null : o.toString();
        }

        int i(String col) throws SQLException {
            Integer v = iN(col);
            return v == null ? 0 : v;
        }

        Integer iN(String col) throws SQLException {
            Long v = lN(col);
            return v == null ? null : (int) (long) v;
        }

        Long lN(String col) throws SQLException {
            if (!colunas.contains(col)) return null;
            Object o = rs.getObject(col);
            if (o == null) return null;
            if (o instanceof Number n) return n.longValue();
            try {
                return (long) Double.parseDouble(o.toString());
            } catch (NumberFormatException e) {
                return null;
            }
        }

        Double dN(String col) throws SQLException {
            if (!colunas.contains(col)) return null;
            Object o = rs.getObject(col);
            if (o == null) return null;
            if (o instanceof Number n) return n.doubleValue();
            try {
                return Double.parseDouble(o.toString());
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    /**
     * Atributos do banco ({"ritmo","finalizacao","passe","drible","defesa","fisico","goleiro"})
     * na ordem do motor: goleiro, velocidade, passe, armação, desarme, finalização, técnica.
     */
    static float[] atributos(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            JsonElement e = JsonParser.parseString(json);
            if (!e.isJsonObject()) return null;
            JsonObject o = e.getAsJsonObject();
            float gol = num(o, "goleiro"), rit = num(o, "ritmo"), pas = num(o, "passe"), dri = num(o, "drible"),
                    def = num(o, "defesa"), fin = num(o, "finalizacao"), fis = num(o, "fisico");
            if (rit < 0 && pas < 0 && fin < 0 && def < 0 && gol < 0) return null;
            float media = 0;
            int n = 0;
            for (float v : new float[]{rit, pas, dri, def, fin, fis}) if (v >= 0) { media += v; n++; }
            media = n == 0 ? 50 : media / n;
            float[] a = new float[7];
            a[0] = gol >= 0 ? gol : 20;
            a[1] = rit >= 0 ? rit : media;
            a[2] = pas >= 0 ? pas : media;
            a[3] = pas >= 0 && dri >= 0 ? (pas + dri) / 2 : (dri >= 0 ? dri : media);
            a[4] = def >= 0 ? (fis >= 0 ? 0.8f * def + 0.2f * fis : def) : media;
            a[5] = fin >= 0 ? fin : media;
            a[6] = dri >= 0 ? dri : media;
            return a;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static float num(JsonObject o, String k) {
        try {
            return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsFloat() : -1;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private static List<String> lista(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<String> l = GSON.fromJson(json, new TypeToken<List<String>>() {}.getType());
            return l == null ? List.of() : l;
        } catch (JsonParseException | IllegalStateException e) {
            return List.of();
        }
    }
}
