package br.futebas.editor;

import br.futebas.dados.BancoMundo;
import br.futebas.dados.Db;
import br.futebas.dados.Formato;
import br.futebas.mundo.Posicao;
import com.google.gson.Gson;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Aplica uma {@link Edicao} sobre o banco: devolve uma CÓPIA do {@link BancoMundo} com os clubes,
 * jogadores e divisões editados (o original não muda) e a lista de problemas.
 * <p>
 * O mundo fica coerente antes de o jogo começar: cada clube numa divisão só por pirâmide (a do
 * país, ou a do estadual de um estado), níveis seguidos (1, 2, 3...), o tamanho de cada divisão
 * igual ao número de clubes dela, quem cai de uma divisão = quem sobe da de baixo, jogadores só
 * em clubes que existem e todo clube de divisão editada com pelo menos 18 jogadores (o que faltar
 * vira jogador gerado). Divisão criada ganha formato de pontos corridos e as datas da divisão
 * vizinha. Problemas que impedem um mundo coerente são {@code erros}; o resto, {@code avisos}.
 */
public final class AplicadorEdicao {
    private AplicadorEdicao() {}

    /** Elenco mínimo de um clube de divisão editada (o que faltar é gerado). */
    public static final int ELENCO_MINIMO = 18;
    /** Tamanho do elenco gerado para um clube novo no Editor. */
    public static final int ELENCO_NOVO = 22;
    public static final int IDADE_MIN = 15, IDADE_MAX = 45, ANO = br.futebas.Balanceamento.ANO_INICIAL;

    private static final Gson GSON = new Gson();

    public record Resultado(BancoMundo db, List<String> erros, List<String> avisos) {
        public boolean ok() { return erros.isEmpty(); }
    }

    /** Banco para um jogo (novo ou carregado) com a edição em JSON; sem edição, o próprio banco. */
    public static BancoMundo paraJogo(BancoMundo base, String json) {
        if (json == null || json.isBlank()) return base;
        return aplicar(base, Edicao.deJson(json)).db();
    }

    // ================================================================== pirâmides
    /** É divisão (liga nacional com nível ou estadual)? Só essas o Editor mexe. */
    public static boolean ehDivisao(Db.Competicao c) {
        if (c == null) return false;
        return ("nacional".equals(c.ambito()) && c.divisao() != null) || "estadual".equals(c.ambito());
    }

    /** Chave da pirâmide: "nacional:BRA" ou "estadual:BRA:SP"; null se não é divisão. */
    public static String piramide(Db.Competicao c) {
        if (!ehDivisao(c)) return null;
        String pais = c.pais() == null ? "BRA" : c.pais();
        return "estadual".equals(c.ambito()) ? "estadual:" + pais + ":" + (c.uf() == null ? "" : c.uf()) : "nacional:" + pais;
    }

    public static String piramide(String tipo, String pais, String uf) {
        return "estadual".equals(tipo) ? "estadual:" + pais + ":" + (uf == null ? "" : uf) : "nacional:" + pais;
    }

    private static final Pattern NIVEL_ID = Pattern.compile("^est-[a-z]{2}-(\\d)$");

    /** Nível na pirâmide (o mesmo critério do motor). */
    public static int nivel(Db.Competicao c) {
        if (c.divisao() != null && c.divisao() >= 1) return c.divisao();
        Matcher mt = NIVEL_ID.matcher(c.id());
        return mt.find() ? Math.max(1, Integer.parseInt(mt.group(1))) : 1;
    }

    /** Divisões de uma pirâmide, do nível 1 para baixo. */
    public static List<Db.Competicao> divisoes(BancoMundo db, String chave) {
        List<Db.Competicao> l = new ArrayList<>();
        for (Db.Competicao c : db.competicoes.values()) if (chave.equals(piramide(c))) l.add(c);
        l.sort(Comparator.comparingInt(AplicadorEdicao::nivel).thenComparing(Db.Competicao::id));
        return l;
    }

    /** Formato atual (o mais recente) de uma divisão; null se não houver. */
    public static Formato formato(BancoMundo db, String compId) {
        List<Db.FormatoLinha> l = db.formatos.get(compId);
        if (l == null || l.isEmpty()) return null;
        Db.FormatoLinha f = db.formato(compId, ANO);
        return (f != null ? f : l.get(l.size() - 1)).formato();
    }

    // ================================================================== aplicar
    public static Resultado aplicar(BancoMundo base, Edicao e) {
        return new Execucao(base, e).rodar();
    }

    private static final class Execucao {
        final BancoMundo db;
        final Edicao e;
        final List<String> erros = new ArrayList<>(), avisos = new ArrayList<>();
        final Set<String> piramidesMexidas = new LinkedHashSet<>();
        final Map<String, Edicao.DivisaoEd> edDiv = new HashMap<>();

        Execucao(BancoMundo base, Edicao e) {
            this.db = base.copia();
            this.e = e;
        }

        Resultado rodar() {
            clubes();
            removidas();
            aplicarDivisoes();
            jogadores();
            exclusividade();
            niveis();
            tamanhosEAcesso();
            paisesDosClubes();
            completarElencos();
            return new Resultado(db, erros, avisos);
        }

        // ------------------------------------------------------------ clubes
        void clubes() {
            for (Edicao.ClubeEd c : e.clubes) {
                Db.Clube o = db.clubes.get(c.id);
                if (c.novo) {
                    if (o != null) {
                        erros.add("O clube criado \"" + nome(c.nome, c.id) + "\" usa um código que já existe no banco (" + c.id + ").");
                        continue;
                    }
                    if (c.nome == null || c.nome.isBlank()) {
                        erros.add("Um clube criado está sem nome.");
                        continue;
                    }
                    if (c.pais == null || db.pais(c.pais) == null) {
                        erros.add("O clube " + c.nome + " está sem país válido.");
                        continue;
                    }
                    double rep = c.reputacao == null ? 40 : limitar(c.reputacao, 1, 100);
                    db.clubes.put(c.id, new Db.Clube(c.id, c.nome.trim(), c.nome.trim(), sigla(c.sigla, c.nome), c.cidade, uf(c.pais, c.uf), c.pais,
                            null, cor(c.cor1, "#1f6f43"), cor(c.cor2, "#ffffff"), vazio(c.estadio), c.capacidade, rep, rep, c.orcamento,
                            escudo(c.escudo), List.of()));
                } else {
                    if (o == null) {
                        avisos.add("O clube " + nome(c.nome, c.id) + " não existe mais no banco; a edição dele foi ignorada.");
                        continue;
                    }
                    String pais = c.pais != null && db.pais(c.pais) != null ? c.pais : o.pais();
                    String novoNome = c.nome != null && !c.nome.isBlank() ? c.nome.trim() : o.nome();
                    Double rep = c.reputacao != null ? Double.valueOf(limitar(c.reputacao, 1, 100)) : o.reputacao();
                    db.clubes.put(o.id(), new Db.Clube(o.id(), novoNome, c.nome != null && !c.nome.isBlank() ? novoNome : o.nomeCompleto(),
                            c.sigla != null && !c.sigla.isBlank() ? c.sigla.trim().toUpperCase() : o.sigla(),
                            c.cidade != null ? vazio(c.cidade) : o.cidade(), c.uf != null || c.pais != null ? uf(pais, c.uf != null ? c.uf : o.uf()) : o.uf(), pais,
                            o.fundacao(), c.cor1 != null ? cor(c.cor1, o.cor1()) : o.cor1(), c.cor2 != null ? cor(c.cor2, o.cor2()) : o.cor2(),
                            c.estadio != null ? vazio(c.estadio) : o.estadio(), c.capacidade != null ? c.capacidade : o.capacidade(),
                            rep, c.reputacao != null ? rep : o.torcida(), c.orcamento != null ? c.orcamento : o.orcamentoRef(),
                            c.escudo != null ? escudo(c.escudo) : o.escudoPng(), o.rivais()));
                }
            }
        }

        // ------------------------------------------------------------ divisões
        void removidas() {
            for (String id : e.divisoesRemovidas) {
                Db.Competicao c = db.competicoes.get(id);
                if (c == null) continue;
                if (!ehDivisao(c)) {
                    avisos.add("Só divisões podem ser excluídas: " + c.nome() + " continua no jogo.");
                    continue;
                }
                piramidesMexidas.add(piramide(c));
                db.competicoes.remove(id);
                db.formatos.remove(id);
                db.definirParticipantes(id, String.valueOf(ANO), List.of());
                db.calendarios.removeIf(x -> id.equals(x.competicaoId()));
            }
        }

        void aplicarDivisoes() {
            for (Edicao.DivisaoEd d : e.divisoes) {
                if (e.divisoesRemovidas.contains(d.id)) continue;
                Db.Competicao o = db.competicoes.get(d.id);
                Db.Competicao c;
                if (d.novo) {
                    if (o != null) {
                        erros.add("A divisão criada \"" + nome(d.nome, d.id) + "\" usa um código que já existe (" + d.id + ").");
                        continue;
                    }
                    if (d.nome == null || d.nome.isBlank()) {
                        erros.add("Uma divisão criada está sem nome.");
                        continue;
                    }
                    Db.Pais p = d.pais == null ? null : db.pais(d.pais);
                    if (p == null) {
                        erros.add("A divisão " + d.nome + " está sem país válido.");
                        continue;
                    }
                    boolean est = "estadual".equals(d.tipo);
                    if (est && (d.uf == null || d.uf.isBlank())) {
                        erros.add("A divisão estadual " + d.nome + " precisa do estado (UF).");
                        continue;
                    }
                    c = new Db.Competicao(d.id, d.nome.trim(), est ? "estadual" : "nacional", d.pais, est ? d.uf.toUpperCase() : null,
                            p.confederacao(), d.nivel == null ? 99 : Math.max(1, d.nivel), null, null);
                    db.competicoes.put(c.id(), c);
                    Formato f = simples(Edicao.FORMATO_TURNO.equals(d.formato) ? 1 : 2);
                    db.formatos.put(c.id(), new ArrayList<>(List.of(new Db.FormatoLinha(c.id(), 2000, null, f, "editor"))));
                    datasDaVizinha(c);
                } else {
                    if (o == null) {
                        avisos.add("A divisão " + nome(d.nome, d.id) + " não existe mais no banco; a edição dela foi ignorada.");
                        continue;
                    }
                    if (!ehDivisao(o)) {
                        avisos.add(o.nome() + " não é uma divisão; a edição foi ignorada.");
                        continue;
                    }
                    c = new Db.Competicao(o.id(), d.nome != null && !d.nome.isBlank() ? d.nome.trim() : o.nome(), o.ambito(), o.pais(), o.uf(),
                            o.confederacao(), d.nivel != null ? Integer.valueOf(Math.max(1, d.nivel)) : o.divisao(), o.calendario(), o.logoPng());
                    db.competicoes.put(c.id(), c);
                    if (Edicao.FORMATO_TURNO.equals(d.formato) || Edicao.FORMATO_RETURNO.equals(d.formato)) {
                        int turnos = Edicao.FORMATO_TURNO.equals(d.formato) ? 1 : 2;
                        mudarFormatos(c.id(), f -> {
                            f.fases = simples(turnos).fases;
                            f.observacoes = "Formato escolhido no Editor.";
                        });
                        if (db.formatos.get(c.id()) == null)
                            db.formatos.put(c.id(), new ArrayList<>(List.of(new Db.FormatoLinha(c.id(), 2000, null, simples(turnos), "editor"))));
                    }
                }
                edDiv.put(c.id(), d);
                piramidesMexidas.add(piramide(c));
                if (d.clubes != null) {
                    List<String> l = new ArrayList<>();
                    for (String id : d.clubes) {
                        if (!db.clubes.containsKey(id)) {
                            avisos.add("Clube " + id + " não existe mais: saiu de " + c.nome() + ".");
                            continue;
                        }
                        if (!l.contains(id)) l.add(id);
                    }
                    db.definirParticipantes(c.id(), temporada(c.id()), l);
                }
            }
        }

        String temporada(String compId) {
            for (Db.LigaClube l : db.ligasClubes) if (compId.equals(l.competicaoId())) return l.temporada();
            return String.valueOf(ANO);
        }

        /** Divisão nova: as datas da divisão mais próxima da mesma pirâmide (senão, 24/jan a 29/nov). */
        void datasDaVizinha(Db.Competicao c) {
            Db.CalendarioLinha melhor = null;
            int dist = Integer.MAX_VALUE;
            for (Db.Competicao x : db.competicoes.values()) {
                if (x == c || !piramide(c).equals(piramide(x))) continue;
                Db.CalendarioLinha cal = db.calendario(x.id(), ANO);
                if (cal == null || cal.de() == null || cal.ate() == null) continue;
                int dd = Math.abs(nivel(x) - nivel(c));
                if (dd < dist) {
                    dist = dd;
                    melhor = cal;
                }
            }
            if (melhor != null) {
                db.calendarios.add(new Db.CalendarioLinha(c.pais(), c.id(), melhor.temporada(), melhor.de(), melhor.ate()));
            } else if ("nacional".equals(c.ambito())) {
                db.calendarios.add(new Db.CalendarioLinha(c.pais(), c.id(), String.valueOf(ANO), ANO + "-01-24", ANO + "-11-29"));
            }
        }

        // ------------------------------------------------------------ jogadores
        void jogadores() {
            for (Edicao.JogadorEd j : e.jogadores) {
                Db.Jogador o = db.jogadores.get(j.id);
                if (j.novo) {
                    if (o != null) {
                        erros.add("O jogador criado " + nome(j.nomeConhecido, j.nome) + " usa um código que já existe (" + j.id + ").");
                        continue;
                    }
                    if (j.nome == null || j.nome.isBlank()) {
                        erros.add("Um jogador criado está sem nome.");
                        continue;
                    }
                    String pais = j.pais != null && db.pais(j.pais) != null ? j.pais : null;
                    if (pais == null) {
                        erros.add("O jogador " + j.nome + " está sem nacionalidade válida.");
                        continue;
                    }
                    int ano = j.anoNascimento == null ? 2000 : j.anoNascimento;
                    if (!idadeOk(ano)) {
                        erros.add("O jogador " + j.nome + " precisa ter entre " + IDADE_MIN + " e " + IDADE_MAX + " anos em " + ANO + " (nascido entre "
                                + (ANO - IDADE_MAX) + " e " + (ANO - IDADE_MIN) + ").");
                        continue;
                    }
                    int forca = j.forca == null ? 60 : (int) limitar(j.forca, 1, 99);
                    int pot = j.potencial == null ? forca : (int) limitar(Math.max(forca, j.potencial), 1, 99);
                    String clube = clubeDoJogador(j, null);
                    String conhecido = j.nomeConhecido != null && !j.nomeConhecido.isBlank() ? j.nomeConhecido.trim() : j.nome.trim();
                    db.jogadores.put(j.id, new Db.Jogador(j.id, j.nome.trim(), conhecido, ano + "-07-01", pais, null, posicao(j.posicao, "MC"),
                            lista(j.posicoesSec), pe(j.pe, "D"), null, clube, null, null, null, null, forca, pot, null, lista(j.caracteristicas),
                            "gerado", null, 0));
                } else {
                    if (o == null) {
                        avisos.add("O jogador " + nome(j.nomeConhecido, j.nome != null ? j.nome : String.valueOf(j.id)) + " não existe mais no banco; a edição foi ignorada.");
                        continue;
                    }
                    int ano = j.anoNascimento != null ? j.anoNascimento : o.anoNascimento();
                    if (j.anoNascimento != null && !idadeOk(ano)) {
                        erros.add(o.nomeExibicao() + ": a idade precisa ficar entre " + IDADE_MIN + " e " + IDADE_MAX + " anos em " + ANO + ".");
                        ano = o.anoNascimento();
                    }
                    int forca = j.forca != null ? (int) limitar(j.forca, 1, 99) : o.forca();
                    int pot = j.potencial != null ? (int) limitar(j.potencial, 1, 99) : o.potencial();
                    pot = Math.max(pot, forca);
                    String nasc = j.anoNascimento == null ? o.nascimento() : ano + (o.nascimento() != null && o.nascimento().length() >= 10 ? o.nascimento().substring(4, 10) : "-07-01");
                    String clube = clubeDoJogador(j, o.clubeId());
                    boolean mudouClube = !java.util.Objects.equals(clube, o.clubeId());
                    // atributos do banco só valem para a força do banco: força editada = atributos refeitos pelo jogo
                    float[] atr = j.forca != null && j.forca != o.forca() ? null : o.atributos();
                    db.jogadores.put(o.id(), new Db.Jogador(o.id(), j.nome != null && !j.nome.isBlank() ? j.nome.trim() : o.nome(),
                            j.nomeConhecido != null && !j.nomeConhecido.isBlank() ? j.nomeConhecido.trim() : o.nomeConhecido(), nasc,
                            j.pais != null && db.pais(j.pais) != null ? j.pais : o.pais(), o.pais2(),
                            j.posicao != null ? posicao(j.posicao, o.posicao()) : o.posicao(), j.posicoesSec != null ? lista(j.posicoesSec) : o.posicoesSec(),
                            j.pe != null ? pe(j.pe, o.pe()) : o.pe(), o.altura(), clube, mudouClube ? null : o.emprestadoDe(),
                            mudouClube ? null : o.contratoAte(), mudouClube ? null : o.camisa(), o.valorMercado(), forca, pot, atr,
                            j.caracteristicas != null ? lista(j.caracteristicas) : o.caracteristicas(), o.origem(), o.fotoPng(), o.numFontes()));
                }
            }
        }

        String clubeDoJogador(Edicao.JogadorEd j, String atual) {
            if (j.clube == null) return atual;
            if (j.clube.isEmpty()) return null;
            if (!db.clubes.containsKey(j.clube)) {
                avisos.add(nome(j.nomeConhecido, j.nome != null ? j.nome : String.valueOf(j.id)) + ": o clube " + j.clube + " não existe; ficou sem clube.");
                return null;
            }
            return j.clube;
        }

        // ------------------------------------------------------------ coerência das pirâmides
        /** Cada clube numa divisão só por pirâmide: a lista editada vale; o clube sai das outras. */
        void exclusividade() {
            for (String chave : piramidesMexidas) {
                List<Db.Competicao> divs = divisoes(db, chave);
                Map<String, String> explicito = new HashMap<>();
                for (Db.Competicao c : divs) {
                    Edicao.DivisaoEd d = edDiv.get(c.id());
                    if (d == null || d.clubes == null) continue;
                    for (String id : db.participantesIniciais(c.id())) {
                        String ja = explicito.putIfAbsent(id, c.id());
                        if (ja != null && !ja.equals(c.id()))
                            erros.add(nomeClube(id) + " está em duas divisões: " + db.competicoes.get(ja).nome() + " e " + c.nome() + ".");
                    }
                }
                for (Db.Competicao c : divs) {
                    Edicao.DivisaoEd d = edDiv.get(c.id());
                    if (d != null && d.clubes != null) continue;
                    List<String> atual = db.participantesIniciais(c.id());
                    List<String> fica = new ArrayList<>();
                    for (String id : atual) if (!explicito.containsKey(id)) fica.add(id);
                    if (fica.size() != atual.size()) db.definirParticipantes(c.id(), temporada(c.id()), fica);
                }
            }
        }

        /** Níveis seguidos em cada pirâmide mexida (1, 2, 3...), na ordem escolhida. */
        void niveis() {
            for (String chave : piramidesMexidas) {
                List<Db.Competicao> divs = divisoes(db, chave);
                // empate de nível: a divisão editada (que pediu o nível) fica na frente
                divs.sort(Comparator.comparingInt(AplicadorEdicao::nivel)
                        .thenComparingInt(c -> edDiv.containsKey(c.id()) && edDiv.get(c.id()).nivel != null ? 0 : 1)
                        .thenComparing(Db.Competicao::id));
                for (int i = 0; i < divs.size(); i++) {
                    Db.Competicao c = divs.get(i);
                    int n = i + 1;
                    if (nivel(c) == n && c.divisao() != null) continue;
                    if ("estadual".equals(c.ambito()) && c.divisao() == null && nivel(c) == n) continue;
                    db.competicoes.put(c.id(), new Db.Competicao(c.id(), c.nome(), c.ambito(), c.pais(), c.uf(), c.confederacao(), n, c.calendario(), c.logoPng()));
                }
            }
        }

        /** Tamanho = clubes da divisão; quem cai de uma = quem sobe da de baixo. */
        void tamanhosEAcesso() {
            for (String chave : piramidesMexidas) {
                List<Db.Competicao> divs = divisoes(db, chave);
                for (Db.Competicao c : divs) {
                    int n = db.participantesIniciais(c.id()).size();
                    if (n < 2) {
                        erros.add(c.nome() + " precisa de pelo menos 2 clubes (tem " + n + ").");
                        continue;
                    }
                    Formato f = formato(db, c.id());
                    if (f == null) {
                        db.formatos.put(c.id(), new ArrayList<>(List.of(new Db.FormatoLinha(c.id(), 2000, null, simples(2), "editor"))));
                        f = formato(db, c.id());
                    }
                    if (f.participantes == null || f.participantes != n) {
                        boolean complexo = f.fases != null && (f.fases.size() > 1 || !"pontos_corridos".equals(f.fases.get(0).tipo));
                        if (complexo && f.participantes != null && edDiv.containsKey(c.id()))
                            avisos.add(c.nome() + " agora tem " + n + " clubes (eram " + f.participantes + ") e segue o formato do banco, com "
                                    + "grupos e fases ajustados pelo jogo. Para um formato simples, escolha \"Turno único\" ou \"Ida e volta\".");
                        mudarFormatos(c.id(), x -> {
                            x.participantes = n;
                            if (x.fases != null && !x.fases.isEmpty()) {
                                Formato.Fase f0 = x.fases.get(0);
                                if (f0.participantes != null) f0.participantes = n;
                                if (f0.fallback != null && f0.fallback.participantes != null) f0.fallback.participantes = n;
                            }
                        });
                    }
                }
                for (int i = 0; i < divs.size(); i++) {
                    Db.Competicao c = divs.get(i);
                    Edicao.DivisaoEd d = edDiv.get(c.id());
                    if (i == 0) {
                        Formato f = formato(db, c.id());
                        if (f != null && f.promovidos != null && f.promovidos != 0) mudarFormatos(c.id(), x -> x.promovidos = 0);
                    }
                    if (i + 1 >= divs.size()) {
                        // última divisão: os que "caem" saem da pirâmide (o motor completa com clubes de fora)
                        if (d != null && d.caem != null) mudarFormatos(c.id(), x -> x.rebaixados = Math.max(0, d.caem));
                        continue;
                    }
                    Db.Competicao b = divs.get(i + 1);
                    Edicao.DivisaoEd db2 = edDiv.get(b.id());
                    Integer caem = d != null ? d.caem : null, sobem = db2 != null ? db2.sobem : null;
                    if (caem != null && sobem != null && !caem.equals(sobem)) {
                        erros.add("Caem " + caem + " da " + c.nome() + ", mas sobem " + sobem + " da " + b.nome() + ". Os dois números precisam ser iguais.");
                        continue;
                    }
                    Integer k = caem != null ? caem : sobem;
                    if (k == null) {
                        // nada pedido: completa o que faltar no banco com o número do outro lado
                        Formato fc = formato(db, c.id()), fb = formato(db, b.id());
                        Integer r = fc == null ? null : fc.rebaixados, p = fb == null ? null : fb.promovidos;
                        if (r == null && p != null) k = p;
                        else if (p == null && r != null) k = r;
                        else continue; // os dois do banco (ou nenhum): fica como o motor já trata
                    }
                    int kk = Math.max(0, k);
                    int nc = db.participantesIniciais(c.id()).size(), nb = db.participantesIniciais(b.id()).size();
                    if (kk >= nc || kk >= nb) {
                        if (d == null && db2 == null) continue; // dado do banco entre divisões que ninguém mexeu
                        erros.add(kk + " trocando entre " + c.nome() + " (" + nc + " clubes) e " + b.nome() + " (" + nb
                                + " clubes) é demais: tem que ser menor que o número de clubes de cada uma.");
                        continue;
                    }
                    mudarFormatos(c.id(), x -> x.rebaixados = kk);
                    mudarFormatos(b.id(), x -> x.promovidos = kk);
                }
            }
        }

        /** Clube numa divisão de outro país não dá: o motor monta as divisões país por país. */
        void paisesDosClubes() {
            for (String chave : piramidesMexidas) {
                for (Db.Competicao c : divisoes(db, chave)) {
                    String pais = c.pais() == null ? "BRA" : c.pais();
                    for (String id : db.participantesIniciais(c.id())) {
                        Db.Clube cl = db.clubes.get(id);
                        if (cl != null && !pais.equals(cl.pais()))
                            erros.add(cl.nome() + " é de " + nomePais(cl.pais()) + " e não pode jogar " + c.nome() + " (" + nomePais(pais) + ").");
                    }
                }
            }
            // clube que mudou de país e ficou numa divisão antiga (pirâmide não mexida)
            for (Edicao.ClubeEd ce : e.clubes) {
                if (ce.novo || ce.pais == null) continue;
                Db.Clube cl = db.clubes.get(ce.id);
                if (cl == null) continue;
                for (Db.Competicao c : db.competicoes.values()) {
                    if (!ehDivisao(c) || piramidesMexidas.contains(piramide(c))) continue;
                    String pais = c.pais() == null ? "BRA" : c.pais();
                    if (!pais.equals(cl.pais()) && db.participantesIniciais(c.id()).contains(cl.id()))
                        erros.add(cl.nome() + " é de " + nomePais(cl.pais()) + " e não pode jogar " + c.nome() + " (" + nomePais(pais) + ").");
                }
            }
        }

        /** Clubes criados e clubes de divisões editadas com menos de 18 jogadores: o resto é gerado. */
        void completarElencos() {
            Set<String> alvo = new LinkedHashSet<>();
            for (Edicao.ClubeEd c : e.clubes) if (c.novo && db.clubes.containsKey(c.id)) alvo.add(c.id);
            for (String chave : piramidesMexidas)
                for (Db.Competicao c : divisoes(db, chave)) {
                    Edicao.DivisaoEd d = edDiv.get(c.id());
                    if (d != null && d.clubes != null) alvo.addAll(db.participantesIniciais(c.id()));
                }
            if (alvo.isEmpty()) return;
            // contagem só dos clubes que interessam (os alvos e as divisões deles, para a força de referência)
            Set<String> contar = new HashSet<>(alvo);
            for (Db.Competicao comp : db.competicoes.values()) {
                if (!"nacional".equals(comp.ambito())) continue;
                List<String> p = db.participantesIniciais(comp.id());
                for (String id : alvo) if (p.contains(id)) { contar.addAll(p); break; }
            }
            Map<String, Integer> elenco = new HashMap<>();
            Map<String, double[]> forcaPorClube = new HashMap<>();
            for (Db.Jogador j : db.jogadores.values()) {
                if (j.clubeId() == null || !contar.contains(j.clubeId())) continue;
                elenco.merge(j.clubeId(), 1, Integer::sum);
                double[] s = forcaPorClube.computeIfAbsent(j.clubeId(), k -> new double[2]);
                s[0] += j.forca();
                s[1]++;
            }
            List<String> ordem = new ArrayList<>(alvo);
            ordem.sort(null);
            int proximo = Edicao.ID_COMPLETAR_BASE;
            for (String id : ordem) {
                int tem = elenco.getOrDefault(id, 0);
                if (tem >= ELENCO_MINIMO) continue;
                Db.Clube c = db.clubes.get(id);
                int forca = forcaReferencia(c, forcaPorClube);
                List<Db.Jogador> novos = gerar(db, c.pais(), id, forca, ELENCO_MINIMO - tem, proximo, id.hashCode() * 31L + 7, tem);
                for (Db.Jogador j : novos) db.jogadores.put(j.id(), j);
                proximo += novos.size();
            }
        }

        /** Força dos gerados: a média dos clubes da mesma divisão (senão, pela reputação do clube). */
        int forcaReferencia(Db.Clube c, Map<String, double[]> forcaPorClube) {
            for (Db.Competicao comp : db.competicoes.values()) {
                if (!"nacional".equals(comp.ambito()) || !db.participantesIniciais(comp.id()).contains(c.id())) continue;
                double s = 0;
                int n = 0;
                for (String id : db.participantesIniciais(comp.id())) {
                    double[] f = forcaPorClube.get(id);
                    if (f != null && f[1] >= 11) {
                        s += f[0] / f[1];
                        n++;
                    }
                }
                if (n > 0) return (int) Math.round(s / n);
            }
            double rep = c.reputacao() == null ? 40 : c.reputacao();
            return (int) Math.round(limitar(42 + rep * 0.36, 40, 84));
        }

        void mudarFormatos(String compId, java.util.function.Consumer<Formato> mudanca) {
            List<Db.FormatoLinha> l = db.formatos.get(compId);
            if (l == null) return;
            List<Db.FormatoLinha> novas = new ArrayList<>();
            for (Db.FormatoLinha fl : l) {
                Formato f = GSON.fromJson(GSON.toJson(fl.formato()), Formato.class);
                mudanca.accept(f);
                novas.add(new Db.FormatoLinha(fl.competicaoId(), fl.validoDe(), fl.validoAte(), f, fl.fontes()));
            }
            db.formatos.put(compId, novas);
        }

        String nomeClube(String id) {
            Db.Clube c = db.clubes.get(id);
            return c == null ? id : c.nome();
        }

        String nomePais(String id) {
            Db.Pais p = db.pais(id);
            return p == null || p.nome() == null ? id : p.nome();
        }

        String escudo(String s) {
            if (s == null || s.isBlank()) return null;
            Path p = Path.of(s);
            return (p.isAbsolute() ? p : Edicao.pasta().resolve(s)).toString();
        }
    }

    // ================================================================== formato simples
    /** Pontos corridos em turno único (1) ou ida e volta (2). */
    public static Formato simples(int turnos) {
        Formato f = new Formato();
        f.pontos_vitoria = 3;
        Formato.Fase fase = new Formato.Fase(turnos == 1 ? "Turno único" : "Pontos corridos", "pontos_corridos");
        fase.turnos = turnos;
        f.fases = new ArrayList<>(List.of(fase));
        f.observacoes = "Formato escolhido no Editor.";
        return f;
    }

    // ================================================================== jogadores gerados
    private static final Posicao[] ORDEM_ELENCO = {Posicao.GOL, Posicao.ZAG, Posicao.ZAG, Posicao.LD, Posicao.LE, Posicao.VOL, Posicao.MC,
            Posicao.MEI, Posicao.PE, Posicao.PD, Posicao.CA, Posicao.GOL, Posicao.ZAG, Posicao.ZAG, Posicao.CA, Posicao.MC, Posicao.VOL,
            Posicao.LD, Posicao.LE, Posicao.MEI, Posicao.PE, Posicao.MC};

    /**
     * Jogadores gerados (nome real do país, sempre fictícios) para um clube: posições equilibradas,
     * 18 a 33 anos, força em volta de {@code forcaMedia}. {@code jaTem} = quantos o clube já tem
     * (continua a ordem das posições). Mesma semente = mesmos jogadores.
     */
    public static List<Db.Jogador> gerar(BancoMundo db, String pais, String clubeId, int forcaMedia, int quantos, int idInicial, long semente, int jaTem) {
        Random r = new Random(semente);
        Nomes nomes = Nomes.de(db, pais);
        List<Db.Jogador> l = new ArrayList<>();
        for (int i = 0; i < quantos; i++) {
            Posicao pos = ORDEM_ELENCO[(jaTem + i) % ORDEM_ELENCO.length];
            int idade = 18 + r.nextInt(16);
            int forca = (int) Math.round(limitar(forcaMedia + r.nextGaussian() * 4 - (idade <= 20 ? 3 : 0), 30, 95));
            int pot = (int) limitar(forca + (idade <= 21 ? 4 + r.nextInt(9) : idade <= 25 ? r.nextInt(5) : 0), forca, 99);
            String[] nome = nomes.sortear(r);
            double pe = r.nextDouble();
            l.add(new Db.Jogador(idInicial + i, nome[0] + " " + nome[1], r.nextBoolean() ? nome[0] : nome[0] + " " + nome[1],
                    (ANO - idade) + String.format("-%02d-%02d", 1 + r.nextInt(12), 1 + r.nextInt(28)), pais, null, pos.name(), List.of(),
                    pe < 0.72 ? "D" : pe < 0.96 ? "E" : "A", null, clubeId, null, null, null, null, forca, pot, null, List.of(), "gerado", null, 0));
        }
        return l;
    }

    /** Prenomes e sobrenomes reais do país (pesados pela frequência); país sem nomes usa um da confederação. */
    static final class Nomes {
        final List<Db.Nome> pre = new ArrayList<>(), sob = new ArrayList<>();
        double somaPre, somaSob;

        static Nomes de(BancoMundo db, String pais) {
            Nomes n = new Nomes();
            n.ler(db, pais);
            if (n.pre.isEmpty() || n.sob.isEmpty()) {
                Db.Pais p = db.pais(pais);
                Map<String, Boolean> tentados = new LinkedHashMap<>();
                for (Db.Nome x : db.nomes) {
                    if (x.pais() == null || tentados.containsKey(x.pais())) continue;
                    Db.Pais q = db.pais(x.pais());
                    if (p != null && q != null && p.confederacao() != null && p.confederacao().equals(q.confederacao())) {
                        tentados.put(x.pais(), true);
                        n = new Nomes();
                        n.ler(db, x.pais());
                        if (!n.pre.isEmpty() && !n.sob.isEmpty()) break;
                    }
                }
                if (n.pre.isEmpty() || n.sob.isEmpty()) {
                    n = new Nomes();
                    n.ler(db, "BRA");
                }
            }
            return n;
        }

        void ler(BancoMundo db, String pais) {
            for (Db.Nome x : db.nomes) {
                if (pais == null || !pais.equalsIgnoreCase(x.pais()) || x.nome() == null || x.nome().isBlank()) continue;
                if ("prenome".equalsIgnoreCase(x.tipo())) {
                    pre.add(x);
                    somaPre += Math.max(1, x.freq());
                } else if ("sobrenome".equalsIgnoreCase(x.tipo())) {
                    sob.add(x);
                    somaSob += Math.max(1, x.freq());
                }
            }
        }

        String[] sortear(Random r) {
            if (pre.isEmpty() || sob.isEmpty()) return new String[] {"Jogador", String.valueOf(1 + r.nextInt(999))};
            return new String[] {um(pre, somaPre, r), um(sob, somaSob, r)};
        }

        private static String um(List<Db.Nome> l, double soma, Random r) {
            double x = r.nextDouble() * soma;
            for (Db.Nome n : l) {
                x -= Math.max(1, n.freq());
                if (x <= 0) return n.nome();
            }
            return l.get(l.size() - 1).nome();
        }
    }

    // ================================================================== utilidades
    public static boolean idadeOk(int anoNascimento) {
        int idade = ANO - anoNascimento;
        return idade >= IDADE_MIN && idade <= IDADE_MAX;
    }

    static double limitar(double v, double a, double b) {
        return Math.max(a, Math.min(b, v));
    }

    static String nome(String preferido, String alternativo) {
        return preferido != null && !preferido.isBlank() ? preferido : alternativo;
    }

    static String vazio(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    static String sigla(String s, String nome) {
        if (s != null && !s.isBlank()) return s.trim().toUpperCase();
        String t = Edicao.slug(nome).replace("-", "").toUpperCase();
        return t.length() >= 3 ? t.substring(0, 3) : t;
    }

    static String uf(String pais, String uf) {
        return "BRA".equals(pais) && uf != null && !uf.isBlank() ? uf.trim().toUpperCase() : null;
    }

    static String cor(String c, String padrao) {
        return c != null && c.matches("#[0-9a-fA-F]{6}") ? c.toLowerCase() : padrao;
    }

    static String posicao(String p, String padrao) {
        if (p == null) return padrao;
        for (Posicao x : Posicao.values()) if (x.name().equalsIgnoreCase(p)) return x.name();
        return padrao;
    }

    static String pe(String p, String padrao) {
        return p != null && (p.equals("D") || p.equals("E") || p.equals("A")) ? p : padrao;
    }

    static List<String> lista(List<String> l) {
        if (l == null) return List.of();
        List<String> r = new ArrayList<>();
        for (String s : l) if (s != null && !s.isBlank() && !r.contains(s)) r.add(s);
        return r;
    }

    /** Clubes de uma pirâmide e em que divisão cada um está (para a tela). */
    public static Map<String, String> divisaoDosClubes(BancoMundo db, String chave) {
        Map<String, String> m = new HashMap<>();
        for (Db.Competicao c : divisoes(db, chave)) for (String id : db.participantesIniciais(c.id())) m.putIfAbsent(id, c.id());
        return m;
    }

    /** Todas as chaves de pirâmide do banco. */
    public static Set<String> piramides(BancoMundo db) {
        Set<String> s = new HashSet<>();
        for (Db.Competicao c : db.competicoes.values()) {
            String k = piramide(c);
            if (k != null) s.add(k);
        }
        return s;
    }
}
