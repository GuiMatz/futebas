package br.futebas.editor;

import br.futebas.dados.BancoMundo;
import br.futebas.dados.Db;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * O estado do Editor sem tela: a edição aberta, o arquivo, "não salvo", o desfazer e a
 * {@link #visao()} (o banco com a edição aplicada, igual ao que o jogo novo vai usar). Todas as
 * ações (criar, mover, excluir...) passam por {@link #mudar}, que guarda o passo para desfazer e
 * recalcula a visão. A tela só lê da visão e chama estas ações.
 */
public final class EstadoEditor {
    public final BancoMundo base;
    private Edicao edicao;
    private Path arquivo;
    private boolean sujo;
    private final Deque<String[]> desfazer = new ArrayDeque<>();
    private AplicadorEdicao.Resultado visao;
    private Map<String, List<Integer>> elencos;
    private final List<Runnable> ouvintes = new ArrayList<>();
    public static final int LIMITE_DESFAZER = 60;

    public EstadoEditor(BancoMundo base, Edicao edicao, Path arquivo) {
        this.base = base;
        this.edicao = edicao;
        this.arquivo = arquivo;
        recalcular();
    }

    /** Edição vazia nova ("Minha edição", "Minha edição 2"...). */
    public static Edicao nova() {
        Edicao e = new Edicao();
        String n = "Minha edição";
        for (int i = 2; Files.exists(Edicao.arquivo(n)); i++) n = "Minha edição " + i;
        e.nome = n;
        return e;
    }

    public Edicao edicao() { return edicao; }

    public Path arquivo() { return arquivo; }

    public boolean sujo() { return sujo; }

    public AplicadorEdicao.Resultado visao() { return visao; }

    public BancoMundo db() { return visao.db(); }

    public void aoMudar(Runnable r) { ouvintes.add(r); }

    public boolean podeDesfazer() { return !desfazer.isEmpty(); }

    /** O que o próximo "Desfazer" desfaz (texto curto), ou null. */
    public String proximoDesfazer() { return desfazer.isEmpty() ? null : desfazer.peek()[0]; }

    // ------------------------------------------------------------------ ciclo
    /** Faz uma alteração (com desfazer). */
    public void mudar(String descricao, Consumer<Edicao> acao) {
        String antes = edicao.paraJson();
        acao.accept(edicao);
        limpar(edicao);
        if (antes.equals(edicao.paraJson())) return;
        desfazer.push(new String[] {descricao, antes});
        while (desfazer.size() > LIMITE_DESFAZER) desfazer.removeLast();
        sujo = true;
        recalcular();
        avisar();
    }

    public String desfazer() {
        if (desfazer.isEmpty()) return null;
        String[] passo = desfazer.pop();
        edicao = Edicao.deJson(passo[1]);
        sujo = true;
        recalcular();
        avisar();
        return passo[0];
    }

    public Path salvar() {
        if (arquivo == null || !Edicao.nomeDoArquivo(arquivo).equals(Edicao.nomeDeArquivo(edicao.nome))) {
            Path novo = Edicao.arquivo(edicao.nome);
            if (arquivo != null && !novo.equals(arquivo)) {
                try {
                    Files.deleteIfExists(arquivo); // renomeada
                } catch (java.io.IOException e) {
                    // o antigo fica
                }
            }
            arquivo = novo;
        }
        edicao.salvar(arquivo);
        sujo = false;
        avisar();
        return arquivo;
    }

    /** Volta ao que está no arquivo (ou à edição vazia, se nunca foi salva). */
    public void descartar() {
        edicao = arquivo != null && Files.exists(arquivo) ? Edicao.carregar(arquivo) : novaComNome(edicao.nome);
        desfazer.clear();
        sujo = false;
        recalcular();
        avisar();
    }

    private static Edicao novaComNome(String nome) {
        Edicao e = new Edicao();
        e.nome = nome;
        return e;
    }

    /** Abre outra edição (ou uma nova, com {@code arquivo} null). */
    public void abrir(Edicao e, Path arquivo) {
        this.edicao = e;
        this.arquivo = arquivo;
        desfazer.clear();
        sujo = false;
        recalcular();
        avisar();
    }

    public void renomear(String nome) {
        mudar("renomear a edição", e -> e.nome = Edicao.nomeDeArquivo(nome));
    }

    /** Tira da edição o que ficou igual ao banco (o arquivo guarda só o que mudou de verdade). */
    void limpar(Edicao e) {
        e.clubes.removeIf(c -> !c.novo && igual(c, base.clubes.get(c.id)));
        e.jogadores.removeIf(j -> !j.novo && igual(j, base.jogadores.get(j.id)));
        e.divisoes.removeIf(d -> !d.novo && igual(d, base.competicoes.get(d.id)));
    }

    private static boolean mesmo(Object editado, Object doBanco) {
        return editado == null || editado.equals(doBanco);
    }

    private static boolean igual(Edicao.ClubeEd c, Db.Clube o) {
        if (o == null) return false;
        return mesmo(c.nome, o.nome()) && mesmo(c.sigla, o.sigla()) && mesmo(c.pais, o.pais()) && mesmo(c.uf, o.uf())
                && mesmo(c.cidade, o.cidade()) && mesmo(c.cor1, o.cor1()) && mesmo(c.cor2, o.cor2()) && mesmo(c.estadio, o.estadio())
                && c.escudo == null && mesmo(c.capacidade, o.capacidade()) && mesmo(c.reputacao, o.reputacao()) && mesmo(c.orcamento, o.orcamentoRef());
    }

    private static boolean igual(Edicao.JogadorEd j, Db.Jogador o) {
        if (o == null) return false;
        return mesmo(j.nome, o.nome()) && mesmo(j.nomeConhecido, o.nomeConhecido()) && mesmo(j.pais, o.pais()) && mesmo(j.posicao, o.posicao())
                && mesmo(j.pe, o.pe()) && (j.clube == null || j.clube.equals(o.clubeId() == null ? Edicao.SEM_CLUBE : o.clubeId()))
                && mesmo(j.anoNascimento, o.anoNascimento()) && mesmo(j.forca, o.forca()) && mesmo(j.potencial, o.potencial())
                && mesmo(j.posicoesSec, o.posicoesSec()) && mesmo(j.caracteristicas, o.caracteristicas());
    }

    private boolean igual(Edicao.DivisaoEd d, Db.Competicao o) {
        if (o == null) return false;
        if (d.nome != null && !d.nome.equals(o.nome())) return false;
        if (d.nivel != null && d.nivel != AplicadorEdicao.nivel(o)) return false;
        if (d.formato != null && !Edicao.FORMATO_REAL.equals(d.formato)) return false;
        var f = AplicadorEdicao.formato(base, o.id());
        if (d.sobem != null && (f == null || !d.sobem.equals(f.promovidos))) return false;
        if (d.caem != null && (f == null || !d.caem.equals(f.rebaixados))) return false;
        if (d.clubes != null) {
            List<String> b = base.participantesIniciais(o.id());
            if (b.size() != d.clubes.size() || !new java.util.HashSet<>(b).containsAll(d.clubes)) return false;
        }
        return true;
    }

    private void recalcular() {
        visao = AplicadorEdicao.aplicar(base, edicao);
        synchronized (this) {
            elencos = null;
            nacional = estadual = null;
        }
    }

    private void avisar() {
        for (Runnable r : ouvintes) r.run();
    }

    // ------------------------------------------------------------------ consultas na visão
    /** Jogadores de cada clube (ids), na visão atual. */
    public synchronized List<Integer> elenco(String clubeId) {
        if (elencos == null) {
            Map<String, List<Integer>> m = new HashMap<>();
            for (Db.Jogador j : db().jogadores.values()) if (j.clubeId() != null) m.computeIfAbsent(j.clubeId(), k -> new ArrayList<>()).add(j.id());
            elencos = m;
        }
        return elencos.getOrDefault(clubeId, List.of());
    }

    private Map<String, String> nacional, estadual;

    private synchronized void indexarDivisoes() {
        if (nacional != null) return;
        Map<String, String> n = new HashMap<>(), s = new HashMap<>();
        for (Db.Competicao c : db().competicoes.values()) {
            if (!AplicadorEdicao.ehDivisao(c)) continue;
            Map<String, String> alvo = "estadual".equals(c.ambito()) ? s : n;
            for (String id : db().participantesIniciais(c.id())) {
                String ja = alvo.get(id);
                if (ja == null || AplicadorEdicao.nivel(c) < AplicadorEdicao.nivel(db().competicoes.get(ja))) alvo.put(id, c.id());
            }
        }
        nacional = n;
        estadual = s;
    }

    /** Divisão (id) do clube na pirâmide nacional, ou null. */
    public String divisaoNacional(String clubeId) {
        indexarDivisoes();
        return nacional.get(clubeId);
    }

    /** Divisão (id) do estadual do clube (Brasil), ou null. */
    public String divisaoEstadual(String clubeId) {
        indexarDivisoes();
        return estadual.get(clubeId);
    }

    public String divisaoNa(String clubeId, String piramide) {
        for (Db.Competicao c : AplicadorEdicao.divisoes(db(), piramide)) if (db().participantesIniciais(c.id()).contains(clubeId)) return c.id();
        return null;
    }

    public boolean clubeNovo(String id) {
        Edicao.ClubeEd c = edicao.clube(id);
        return c != null && c.novo;
    }

    public boolean clubeEditado(String id) {
        return edicao.clube(id) != null;
    }

    // ------------------------------------------------------------------ clubes
    /** Entrada da edição para o clube (cria uma vazia para clube do banco). */
    public static Edicao.ClubeEd garantirClube(Edicao e, String id) {
        Edicao.ClubeEd c = e.clube(id);
        if (c == null) {
            c = new Edicao.ClubeEd();
            c.id = id;
            e.clubes.add(c);
        }
        return c;
    }

    /**
     * Cria um clube com elenco gerado de {@link AplicadorEdicao#ELENCO_NOVO} jogadores (editáveis) e,
     * se {@code divisaoId} não for null, já dentro da divisão. Devolve o id.
     */
    public String criarClube(String nome, String pais, String uf, String divisaoId, int forcaElenco) {
        String id = Edicao.novoId("ed-", nome, x -> db().clubes.containsKey(x) || edicao.clube(x) != null);
        Db.Pais p = db().pais(pais);
        mudar("criar " + nome, e -> {
            Edicao.ClubeEd c = new Edicao.ClubeEd();
            c.id = id;
            c.novo = true;
            c.nome = nome.trim();
            c.pais = pais;
            c.uf = uf;
            c.sigla = AplicadorEdicao.sigla(null, nome);
            c.cor1 = p != null && p.cor1() != null ? p.cor1() : "#1f6f43";
            c.cor2 = p != null && p.cor2() != null ? p.cor2() : "#ffffff";
            c.reputacao = (double) Math.max(5, Math.min(95, Math.round((forcaElenco - 42) / 0.36)));
            c.capacidade = (int) (Math.round((3000 + c.reputacao * 450) / 500) * 500);
            e.clubes.add(c);
            for (Db.Jogador j : AplicadorEdicao.gerar(db(), pais, id, forcaElenco, AplicadorEdicao.ELENCO_NOVO, e.proximoJogador,
                    id.hashCode() * 131L + e.proximoJogador, 0)) {
                e.jogadores.add(jogadorEd(j));
                e.proximoJogador = j.id() + 1;
            }
            if (divisaoId != null) {
                Edicao.DivisaoEd d = garantirDivisao(e, divisaoId);
                List<String> l = new ArrayList<>(clubesDe(divisaoId));
                l.add(id);
                d.clubes = l;
            }
        });
        return id;
    }

    /** Exclui um clube criado no Editor: os jogadores criados com ele saem; os outros ficam sem clube. */
    public void excluirClube(String id) {
        if (!clubeNovo(id)) return;
        String nome = edicao.clube(id).nome;
        mudar("excluir " + nome, e -> {
            e.clubes.removeIf(c -> c.id.equals(id));
            e.jogadores.removeIf(j -> j.novo && id.equals(j.clube));
            for (Edicao.JogadorEd j : e.jogadores) if (id.equals(j.clube)) j.clube = Edicao.SEM_CLUBE;
            for (Edicao.DivisaoEd d : e.divisoes) if (d.clubes != null) d.clubes.remove(id);
        });
    }

    /** Desfaz todas as edições de um clube do banco (volta ao original; divisão e jogadores não mudam). */
    public void reverterClube(String id) {
        if (clubeNovo(id)) return;
        mudar("desfazer edições do clube", e -> e.clubes.removeIf(c -> c.id.equals(id)));
    }

    /**
     * Põe o clube na divisão {@code paraId} da pirâmide (ou tira dela, com {@code paraId} null).
     * Sai da divisão em que estava na mesma pirâmide.
     */
    public void moverClube(String clubeId, String piramide, String paraId) {
        String de = divisaoNa(clubeId, piramide);
        if (java.util.Objects.equals(de, paraId)) return;
        Db.Clube c = db().clubes.get(clubeId);
        String nomeC = c == null ? clubeId : c.nome();
        String nomeDiv = paraId == null ? "sem divisão" : db().competicoes.get(paraId).nome();
        mudar("mover " + nomeC + " para " + nomeDiv, e -> {
            if (de != null) {
                Edicao.DivisaoEd d = garantirDivisao(e, de);
                List<String> l = new ArrayList<>(clubesDe(de));
                l.remove(clubeId);
                d.clubes = l;
            }
            if (paraId != null) {
                Edicao.DivisaoEd d = garantirDivisao(e, paraId);
                List<String> l = new ArrayList<>(clubesDe(paraId));
                if (!l.contains(clubeId)) l.add(clubeId);
                d.clubes = l;
            }
        });
    }

    // ------------------------------------------------------------------ jogadores
    public static Edicao.JogadorEd garantirJogador(Edicao e, int id) {
        Edicao.JogadorEd j = e.jogador(id);
        if (j == null) {
            j = new Edicao.JogadorEd();
            j.id = id;
            e.jogadores.add(j);
        }
        return j;
    }

    public boolean jogadorNovo(int id) {
        Edicao.JogadorEd j = edicao.jogador(id);
        return j != null && j.novo;
    }

    public boolean jogadorEditado(int id) {
        return edicao.jogador(id) != null;
    }

    /** Cria um jogador (no clube indicado, ou sem clube) e devolve o id. */
    public int criarJogador(String nome, String pais, String posicao, int anoNascimento, int forca, String clubeId) {
        int id = edicao.proximoJogador;
        mudar("criar " + nome, e -> {
            Edicao.JogadorEd j = new Edicao.JogadorEd();
            j.id = e.proximoJogador++;
            j.novo = true;
            j.nome = nome.trim();
            j.nomeConhecido = nome.trim();
            j.pais = pais;
            j.posicao = posicao;
            j.anoNascimento = anoNascimento;
            j.forca = forca;
            j.potencial = forca + (AplicadorEdicao.ANO - anoNascimento <= 21 ? 6 : 0);
            j.pe = "D";
            j.clube = clubeId == null ? Edicao.SEM_CLUBE : clubeId;
            e.jogadores.add(j);
        });
        return id;
    }

    public void moverJogador(int id, String clubeId) {
        Db.Jogador j = db().jogadores.get(id);
        String destino = clubeId == null ? "sem clube" : db().clubes.containsKey(clubeId) ? db().clubes.get(clubeId).nome() : clubeId;
        mudar("mover " + (j == null ? id : j.nomeExibicao()) + " para " + destino,
                e -> garantirJogador(e, id).clube = clubeId == null ? Edicao.SEM_CLUBE : clubeId);
    }

    public void excluirJogador(int id) {
        if (!jogadorNovo(id)) return;
        mudar("excluir jogador", e -> e.jogadores.removeIf(j -> j.id == id));
    }

    public void reverterJogador(int id) {
        if (jogadorNovo(id)) return;
        mudar("desfazer edições do jogador", e -> e.jogadores.removeIf(j -> j.id == id));
    }

    static Edicao.JogadorEd jogadorEd(Db.Jogador d) {
        Edicao.JogadorEd j = new Edicao.JogadorEd();
        j.id = d.id();
        j.novo = true;
        j.nome = d.nome();
        j.nomeConhecido = d.nomeConhecido();
        j.pais = d.pais();
        j.posicao = d.posicao();
        j.pe = d.pe();
        j.clube = d.clubeId();
        j.anoNascimento = d.anoNascimento();
        j.forca = d.forca();
        j.potencial = d.potencial();
        j.posicoesSec = new ArrayList<>(d.posicoesSec());
        j.caracteristicas = new ArrayList<>(d.caracteristicas());
        return j;
    }

    // ------------------------------------------------------------------ divisões
    public static Edicao.DivisaoEd garantirDivisao(Edicao e, String id) {
        Edicao.DivisaoEd d = e.divisao(id);
        if (d == null) {
            d = new Edicao.DivisaoEd();
            d.id = id;
            e.divisoes.add(d);
        }
        return d;
    }

    public boolean divisaoNova(String id) {
        Edicao.DivisaoEd d = edicao.divisao(id);
        return d != null && d.novo;
    }

    public List<String> clubesDe(String divId) {
        return db().participantesIniciais(divId);
    }

    /** Divisões de uma pirâmide na visão (nível 1 primeiro). */
    public List<Db.Competicao> divisoes(String piramide) {
        return AplicadorEdicao.divisoes(db(), piramide);
    }

    /**
     * Cria uma divisão no nível pedido (as de baixo descem um nível) e devolve o id. Quem sobe e
     * quem cai com as vizinhas começa em 2 (dá para mudar depois).
     */
    public String criarDivisao(String nome, String tipo, String pais, String uf, int nivel, String formato) {
        String chave = AplicadorEdicao.piramide(tipo, pais, uf);
        String id = Edicao.novoId("ed-" + pais.toLowerCase() + "-", nome, x -> db().competicoes.containsKey(x) || edicao.divisao(x) != null);
        List<Db.Competicao> atuais = divisoes(chave);
        int pos = Math.max(1, Math.min(nivel, atuais.size() + 1));
        mudar("criar " + nome, e -> {
            Edicao.DivisaoEd d = new Edicao.DivisaoEd();
            d.id = id;
            d.novo = true;
            d.nome = nome.trim();
            d.tipo = "estadual".equals(tipo) ? "estadual" : "nacional";
            d.pais = pais;
            d.uf = "estadual".equals(tipo) ? uf : null;
            d.nivel = pos;
            d.formato = formato == null ? Edicao.FORMATO_RETURNO : formato;
            d.clubes = new ArrayList<>();
            e.divisoes.add(d);
            // as de baixo descem um nível
            for (int i = pos - 1; i < atuais.size(); i++) garantirDivisao(e, atuais.get(i).id()).nivel = i + 2;
            for (int i = 0; i < pos - 1; i++) {
                Edicao.DivisaoEd x = e.divisao(atuais.get(i).id());
                if (x != null && x.nivel != null) x.nivel = i + 1;
            }
            // acesso com as vizinhas: 2 (ou o que a de cima já manda para baixo)
            if (pos > 1) {
                Db.Competicao cima = atuais.get(pos - 2);
                var fc = AplicadorEdicao.formato(db(), cima.id());
                int k = fc != null && fc.rebaixados != null && fc.rebaixados > 0 ? fc.rebaixados : 2;
                garantirDivisao(e, cima.id()).caem = k;
                d.sobem = k;
            } else d.sobem = 0;
            if (pos - 1 < atuais.size()) {
                Db.Competicao baixo = atuais.get(pos - 1);
                var fb = AplicadorEdicao.formato(db(), baixo.id());
                int k = fb != null && fb.promovidos != null && fb.promovidos > 0 ? fb.promovidos : 2;
                garantirDivisao(e, baixo.id()).sobem = k;
                d.caem = k;
            }
        });
        return id;
    }

    /** Muda o nível de uma divisão, reordenando a pirâmide (as outras abrem espaço). */
    public void definirNivel(String divId, int nivel) {
        Db.Competicao c = db().competicoes.get(divId);
        if (c == null) return;
        String chave = AplicadorEdicao.piramide(c);
        List<Db.Competicao> ordem = new ArrayList<>(divisoes(chave));
        int de = -1;
        for (int i = 0; i < ordem.size(); i++) if (ordem.get(i).id().equals(divId)) de = i;
        int para = Math.max(0, Math.min(ordem.size() - 1, nivel - 1));
        if (de < 0 || de == para) return;
        Db.Competicao x = ordem.remove(de);
        ordem.add(para, x);
        mudar("mudar o nível de " + c.nome(), e -> {
            for (int i = 0; i < ordem.size(); i++) {
                Db.Competicao d = ordem.get(i);
                if (AplicadorEdicao.nivel(d) != i + 1 || d.id().equals(divId)) garantirDivisao(e, d.id()).nivel = i + 1;
            }
        });
    }

    /** Quem sobe desta divisão e quem cai dela; as vizinhas acompanham (cai de cima = sobe de baixo). */
    public void definirAcesso(String divId, Integer sobem, Integer caem) {
        Db.Competicao c = db().competicoes.get(divId);
        if (c == null) return;
        List<Db.Competicao> ordem = divisoes(AplicadorEdicao.piramide(c));
        int i = -1;
        for (int k = 0; k < ordem.size(); k++) if (ordem.get(k).id().equals(divId)) i = k;
        int idx = i;
        mudar("mudar acesso e rebaixamento de " + c.nome(), e -> {
            Edicao.DivisaoEd d = garantirDivisao(e, divId);
            if (sobem != null && idx > 0) {
                d.sobem = sobem;
                garantirDivisao(e, ordem.get(idx - 1).id()).caem = sobem;
            }
            if (caem != null) {
                d.caem = caem;
                if (idx + 1 < ordem.size()) garantirDivisao(e, ordem.get(idx + 1).id()).sobem = caem;
            }
        });
    }

    /** Exclui a divisão (criada: some; do banco: sai do jogo). Os clubes dela ficam sem divisão. */
    public void excluirDivisao(String id) {
        Db.Competicao c = db().competicoes.get(id);
        String nome = c == null ? id : c.nome();
        boolean nova = divisaoNova(id);
        mudar("excluir " + nome, e -> {
            e.divisoes.removeIf(d -> d.id.equals(id));
            if (!nova && !e.divisoesRemovidas.contains(id)) e.divisoesRemovidas.add(id);
        });
    }

    /** Desfaz as edições de uma divisão do banco (nome, nível, formato, clubes). */
    public void reverterDivisao(String id) {
        if (divisaoNova(id)) return;
        mudar("desfazer edições da divisão", e -> e.divisoes.removeIf(d -> d.id.equals(id)));
    }

    /** Clubes do país (para escolher), dos maiores para os menores. */
    public List<Db.Clube> clubesDoPais(String pais) {
        List<Db.Clube> l = new ArrayList<>();
        for (Db.Clube c : db().clubes.values()) if (pais == null || pais.equals(c.pais())) l.add(c);
        l.sort(Comparator.comparingDouble((Db.Clube c) -> c.reputacao() == null ? 0 : -c.reputacao()).thenComparing(Db.Clube::nome));
        return l;
    }
}
