package br.futebas.editor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Uma edição do Editor: o que a pessoa mudou no mundo (clubes, jogadores e divisões), guardado
 * como camada por cima do banco ({@code dados/mundo.sqlite} nunca é alterado). Fica em
 * {@code %USERPROFILE%\Documents\FUTEBAS\editor\<nome>.json} e é aplicada ({@link AplicadorEdicao})
 * quando um jogo NOVO é criado com ela; o jogo salvo leva a edição junto e a reaplica ao carregar.
 * <p>
 * Regras do arquivo: campo ausente ({@code null}) = "como no banco". Entidades criadas têm
 * {@code novo = true} e ids estáveis ({@code ed-...} para clubes e divisões, números a partir de
 * {@link #ID_JOGADOR_BASE} para jogadores).
 */
public final class Edicao {
    public static final int VERSAO = 1;
    /** Primeiro id dos jogadores criados no Editor (o banco usa ids bem menores). */
    public static final int ID_JOGADOR_BASE = 1_900_000_000;
    /** Ids dos jogadores que a aplicação gera para completar elencos curtos (não ficam no arquivo). */
    public static final int ID_COMPLETAR_BASE = 1_950_000_000;
    /** Valor de {@link JogadorEd#clube} para "sem clube" (passe livre). */
    public static final String SEM_CLUBE = "";

    public int versao = VERSAO;
    public String nome;
    public int proximoJogador = ID_JOGADOR_BASE;
    public List<ClubeEd> clubes = new ArrayList<>();
    public List<JogadorEd> jogadores = new ArrayList<>();
    public List<DivisaoEd> divisoes = new ArrayList<>();
    /** Divisões do banco excluídas (os clubes delas ficam sem divisão). */
    public List<String> divisoesRemovidas = new ArrayList<>();

    /** Clube criado ou editado. */
    public static final class ClubeEd {
        public String id;
        public boolean novo;
        public String nome, sigla, pais, uf, cidade, cor1, cor2, estadio;
        /** Imagem do escudo: relativa à pasta do editor ("escudos/x.png") ou caminho absoluto. */
        public String escudo;
        public Integer capacidade;
        /** 1–100: tamanho do clube (torcida, receita, atração de jogadores). */
        public Double reputacao;
        /** Orçamento/receita anual de referência em R$. */
        public Long orcamento;
    }

    /** Jogador criado ou editado. */
    public static final class JogadorEd {
        public int id;
        public boolean novo;
        public String nome, nomeConhecido, pais, posicao, pe;
        /** Id do clube; {@link #SEM_CLUBE} = sem clube; null = como no banco. */
        public String clube;
        public Integer anoNascimento, forca, potencial;
        public List<String> posicoesSec, caracteristicas;
    }

    /** Divisão (liga nacional ou estadual) criada ou editada. */
    public static final class DivisaoEd {
        public String id;
        public boolean novo;
        public String nome, pais, uf;
        /** "nacional" ou "estadual". */
        public String tipo;
        /** Nível na pirâmide (1 = elite). */
        public Integer nivel;
        /** {@link #FORMATO_REAL} (só divisões do banco), {@link #FORMATO_TURNO} ou {@link #FORMATO_RETURNO}. */
        public String formato;
        /** Quantos sobem para a divisão de cima / caem para a de baixo. */
        public Integer sobem, caem;
        /** Clubes da divisão no ano inicial, na ordem; null = como no banco. */
        public List<String> clubes;
    }

    public static final String FORMATO_REAL = "real", FORMATO_TURNO = "turno", FORMATO_RETURNO = "returno";

    // ------------------------------------------------------------------ consultas
    public ClubeEd clube(String id) {
        for (ClubeEd c : clubes) if (c.id.equals(id)) return c;
        return null;
    }

    public JogadorEd jogador(int id) {
        for (JogadorEd j : jogadores) if (j.id == id) return j;
        return null;
    }

    public DivisaoEd divisao(String id) {
        for (DivisaoEd d : divisoes) if (d.id.equals(id)) return d;
        return null;
    }

    public boolean vazia() {
        return clubes.isEmpty() && jogadores.isEmpty() && divisoes.isEmpty() && divisoesRemovidas.isEmpty();
    }

    /** Quantas coisas a edição muda (para a tela). */
    public int alteracoes() {
        return clubes.size() + jogadores.size() + divisoes.size() + divisoesRemovidas.size();
    }

    /** Id novo e estável para um clube ou divisão: "ed-" + texto simplificado, sem repetir {@code usados}. */
    public static String novoId(String prefixo, String nome, java.util.function.Predicate<String> usado) {
        String base = prefixo + slug(nome);
        String id = base;
        for (int i = 2; usado.test(id); i++) id = base + "-" + i;
        return id;
    }

    public static String slug(String s) {
        String t = java.text.Normalizer.normalize(s == null ? "" : s.trim(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (t.length() > 40) t = t.substring(0, 40).replaceAll("-$", "");
        return t.isEmpty() ? "x" : t;
    }

    // ------------------------------------------------------------------ JSON e arquivos
    static Gson gson() {
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    }

    public String paraJson() {
        return gson().toJson(this);
    }

    public static Edicao deJson(String json) {
        try {
            Edicao e = gson().fromJson(json, Edicao.class);
            if (e == null) throw new IllegalArgumentException("Arquivo de edição vazio.");
            if (e.clubes == null) e.clubes = new ArrayList<>();
            if (e.jogadores == null) e.jogadores = new ArrayList<>();
            if (e.divisoes == null) e.divisoes = new ArrayList<>();
            if (e.divisoesRemovidas == null) e.divisoesRemovidas = new ArrayList<>();
            e.clubes.removeIf(c -> c == null || c.id == null || c.id.isBlank());
            e.divisoes.removeIf(d -> d == null || d.id == null || d.id.isBlank());
            e.jogadores.removeIf(j -> j == null);
            for (JogadorEd j : e.jogadores) if (j.novo && j.id >= e.proximoJogador) e.proximoJogador = j.id + 1;
            return e;
        } catch (JsonParseException ex) {
            throw new IllegalArgumentException("Arquivo de edição inválido: " + ex.getMessage(), ex);
        }
    }

    public Edicao copia() {
        return deJson(paraJson());
    }

    /** {@code %USERPROFILE%\Documents\FUTEBAS\editor}. */
    public static Path pasta() {
        return Paths.get(System.getProperty("user.home"), "Documents", "FUTEBAS", "editor");
    }

    public static Path arquivo(String nome) {
        return pasta().resolve(nomeDeArquivo(nome) + ".json");
    }

    /** Nome de arquivo seguro a partir do nome da edição. */
    public static String nomeDeArquivo(String nome) {
        String n = nome == null ? "" : nome.trim().replaceAll("[\\\\/:*?\"<>|]", "").replaceAll("\\s+", " ");
        return n.isEmpty() ? "Minha edição" : n;
    }

    public static Edicao carregar(Path arquivo) {
        try {
            Edicao e = deJson(Files.readString(arquivo, StandardCharsets.UTF_8));
            if (e.nome == null || e.nome.isBlank()) {
                String f = arquivo.getFileName().toString();
                e.nome = f.endsWith(".json") ? f.substring(0, f.length() - 5) : f;
            }
            return e;
        } catch (IOException ex) {
            throw new IllegalStateException("Não foi possível ler " + arquivo + ": " + ex.getMessage(), ex);
        }
    }

    public Path salvar(Path arquivo) {
        try {
            Files.createDirectories(arquivo.getParent());
            Path tmp = arquivo.resolveSibling(arquivo.getFileName() + ".tmp");
            Files.writeString(tmp, paraJson(), StandardCharsets.UTF_8);
            Files.move(tmp, arquivo, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return arquivo;
        } catch (IOException ex) {
            throw new IllegalStateException("Não foi possível salvar " + arquivo + ": " + ex.getMessage(), ex);
        }
    }

    /** Edições salvas, da mais recente para a mais antiga. */
    public static List<Path> salvas() {
        List<Path> l = new ArrayList<>();
        Path p = pasta();
        if (!Files.isDirectory(p)) return l;
        try (Stream<Path> s = Files.list(p)) {
            s.filter(f -> f.getFileName().toString().endsWith(".json") && Files.isRegularFile(f)).forEach(l::add);
        } catch (IOException e) {
            return l;
        }
        l.sort(Comparator.comparingLong((Path f) -> {
            try {
                return -Files.getLastModifiedTime(f).toMillis();
            } catch (IOException e) {
                return 0L;
            }
        }));
        return l;
    }

    /** Nome da edição de um arquivo (sem abrir o JSON inteiro quando der). */
    public static String nomeDoArquivo(Path f) {
        String n = f.getFileName().toString();
        return n.endsWith(".json") ? n.substring(0, n.length() - 5) : n;
    }
}
