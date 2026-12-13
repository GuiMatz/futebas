package br.futebas.ui.editor;

import br.futebas.dados.BancoMundo;
import br.futebas.dados.Db;
import br.futebas.dados.Formato;
import br.futebas.editor.AplicadorEdicao;
import br.futebas.editor.Edicao;
import br.futebas.editor.EstadoEditor;
import br.futebas.ui.comp.Imagens;
import br.futebas.ui.comp.Ui;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Aba Divisões: pirâmide do país à esquerda (nacional por nível, estaduais por UF); a divisão e seus clubes à direita. */
final class PainelDivisoes implements TelaEditor.Painel {
    private static final String CAB = "#";

    private final TelaEditor tela;
    private final HBox raiz = new HBox();
    private final TextField busca = Campos.texto(null, "Buscar divisão");
    private final Button filtroPais;
    private final ListView<String> lista = new ListView<>();
    private final Label contagem = Ui.rotulo("", "item-escolha-meta");
    private final StackPane formArea = new StackPane();
    private String pais = "BRA";
    private String selecionado;
    private boolean recarregando;

    PainelDivisoes(TelaEditor tela) {
        this.tela = tela;
        filtroPais = Campos.botaoPais(tela.estado().db(), pais, p -> {
            pais = p;
            selecionado = null;
            recarregar();
            mostrarFormulario();
        });
        busca.textProperty().addListener((o, a, b) -> recarregar());
        lista.setCellFactory(x -> new ListCell<>() {
            @Override
            protected void updateItem(String id, boolean vazio) {
                super.updateItem(id, vazio);
                setText(null);
                getStyleClass().remove("ed-lista-cabecalho");
                setDisable(false);
                if (vazio || id == null) {
                    setGraphic(null);
                    return;
                }
                if (id.startsWith(CAB)) {
                    getStyleClass().add("ed-lista-cabecalho");
                    setDisable(true);
                    setGraphic(Ui.rotulo(id.substring(1), "dado-rotulo"));
                    return;
                }
                setGraphic(linha(id));
            }
        });
        lista.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
            if (recarregando || b == null) return;
            if (b.startsWith(CAB)) {
                recarregando = true;
                try {
                    if (selecionado != null && lista.getItems().contains(selecionado)) lista.getSelectionModel().select(selecionado);
                    else lista.getSelectionModel().clearSelection();
                } finally {
                    recarregando = false;
                }
                return;
            }
            selecionado = b;
            mostrarFormulario();
        });
        Button novo = Ui.botao("+ Nova divisão", () -> novaDivisao(), "primario");
        novo.setMaxWidth(Double.MAX_VALUE);
        HBox titulo = Ui.linha(8, Ui.rotulo("Divisões", "coluna-titulo"), Ui.espaco(), contagem);
        VBox col = new VBox(8, titulo, filtroPais, busca, lista, novo);
        VBox.setVgrow(lista, Priority.ALWAYS);
        col.getStyleClass().addAll("coluna-escolha", "ed-coluna");
        col.setPrefWidth(340);
        col.setMinWidth(340);
        HBox.setHgrow(formArea, Priority.ALWAYS);
        raiz.getChildren().addAll(col, formArea);
    }

    @Override
    public Node raiz() { return raiz; }

    @Override
    public void atualizar() {
        if (selecionado != null && !tela.estado().db().competicoes.containsKey(selecionado)) selecionado = null;
        recarregar();
        mostrarFormulario();
    }

    void selecionar(String id) {
        Db.Competicao c = tela.estado().db().competicoes.get(id);
        if (c != null && c.pais() != null && !c.pais().equals(pais)) {
            pais = c.pais();
            filtroPais.setUserData(pais);
            filtroPais.setText(null);
            filtroPais.setGraphic(Ui.linha(8, Imagens.bandeira(pais, 13), Ui.rotulo(Campos.pais(tela.estado().db(), pais))));
        }
        busca.setText("");
        selecionado = id;
    }

    private List<String> estaduais() {
        List<String> l = new ArrayList<>();
        for (String p : AplicadorEdicao.piramides(tela.estado().db())) if (p.startsWith("estadual:" + pais + ":")) l.add(p);
        l.sort(Comparator.naturalOrder());
        return l;
    }

    private void recarregar() {
        EstadoEditor est = tela.estado();
        String q = Campos.norm(busca.getText());
        List<String> itens = new ArrayList<>();
        int n = 0;
        List<String> nac = new ArrayList<>();
        for (Db.Competicao c : est.divisoes(AplicadorEdicao.piramide("nacional", pais, null)))
            if (q.isEmpty() || Campos.norm(c.nome()).contains(q)) nac.add(c.id());
        if (!nac.isEmpty()) {
            itens.add(CAB + "Liga nacional");
            itens.addAll(nac);
            n += nac.size();
        }
        for (String p : estaduais()) {
            List<String> es = new ArrayList<>();
            for (Db.Competicao c : est.divisoes(p)) if (q.isEmpty() || Campos.norm(c.nome()).contains(q)) es.add(c.id());
            if (es.isEmpty()) continue;
            itens.add(CAB + "Estadual · " + p.substring(p.lastIndexOf(':') + 1));
            itens.addAll(es);
            n += es.size();
        }
        recarregando = true;
        try {
            lista.getItems().setAll(itens);
            if (selecionado != null && itens.contains(selecionado)) {
                lista.getSelectionModel().select(selecionado);
                lista.scrollTo(Math.max(0, itens.indexOf(selecionado) - 3));
            } else lista.getSelectionModel().clearSelection();
        } finally {
            recarregando = false;
        }
        contagem.setText(n + (n == 1 ? " divisão" : " divisões"));
        lista.setPlaceholder(Ui.paragrafo("Este país ainda não tem divisões no jogo. Crie a primeira com \"+ Nova divisão\".", "texto-suave"));
    }

    private Node linha(String id) {
        EstadoEditor est = tela.estado();
        Db.Competicao c = est.db().competicoes.get(id);
        if (c == null) return null;
        Label n = Ui.rotulo(c.nome());
        n.setMinWidth(0);
        VBox t = new VBox(0, n, Ui.rotulo(est.clubesDe(id).size() + " clubes", "item-escolha-meta"));
        t.setMinWidth(0);
        HBox.setHgrow(t, Priority.ALWAYS);
        HBox h = Ui.linha(10, Ui.rotulo(AplicadorEdicao.nivel(c) + "ª", "ed-nivel"), t);
        Node m = Campos.marca(est.divisaoNova(id), !est.divisaoNova(id) && est.edicao().divisao(id) != null);
        if (m != null) h.getChildren().add(m);
        return h;
    }

    // ------------------------------------------------------------------ formulário
    private void mostrarFormulario() {
        EstadoEditor est = tela.estado();
        Db.Competicao c = selecionado == null ? null : est.db().competicoes.get(selecionado);
        if (c == null) {
            VBox v = Ui.vazio("Escolha uma divisão para mudar nome, nível, formato, acesso e rebaixamento, ou para trocar clubes de divisão.",
                    "+ Nova divisão", this::novaDivisao);
            v.setAlignment(Pos.CENTER);
            formArea.getChildren().setAll(v);
            return;
        }
        ScrollPane sp = Ui.rolar(formulario(est, c));
        sp.getStyleClass().add("ed-form-rolagem");
        formArea.getChildren().setAll(sp);
    }

    private static String formatoAtual(EstadoEditor est, String id) {
        Edicao.DivisaoEd d = est.edicao().divisao(id);
        if (d != null && d.formato != null) return d.formato;
        return est.divisaoNova(id) ? Edicao.FORMATO_RETURNO : Edicao.FORMATO_REAL;
    }

    /** "Pontos corridos, ida e volta" / "3 fases: grupos, mata-mata…" para o formato do banco. */
    private static String descreverFormato(Formato f) {
        if (f == null || f.fases == null || f.fases.isEmpty()) return "pontos corridos";
        if (f.fases.size() == 1) {
            Formato.Fase x = f.fases.get(0);
            if ("pontos_corridos".equals(x.tipo)) return "pontos corridos, " + (x.turnos != null && x.turnos == 1 ? "turno único" : "ida e volta");
            return x.nome == null ? x.tipo : x.nome.toLowerCase();
        }
        List<String> n = new ArrayList<>();
        for (Formato.Fase x : f.fases) n.add(x.nome == null ? String.valueOf(x.tipo).replace('_', ' ') : x.nome);
        return f.fases.size() + " fases: " + String.join(", ", n);
    }

    private Node formulario(EstadoEditor est, Db.Competicao c) {
        BancoMundo db = est.db();
        String id = c.id();
        String chave = AplicadorEdicao.piramide(c);
        List<Db.Competicao> ordem = est.divisoes(chave);
        int nivel = AplicadorEdicao.nivel(c);
        int total = ordem.size();
        boolean topo = nivel <= 1, fundo = nivel >= total;
        boolean nova = est.divisaoNova(id);
        boolean editada = !nova && est.edicao().divisao(id) != null;
        List<String> clubes = est.clubesDe(id);
        Formato f = AplicadorEdicao.formato(db, id);

        // ---------------- topo
        Node trofeu = Imagens.trofeu(id, c.ambito(), c.pais(), 64);
        HBox nomeLinha = Ui.linha(10, Ui.rotulo(c.nome(), "titulo-tela"));
        Node marca = Campos.marca(nova, editada);
        if (marca != null) nomeLinha.getChildren().add(marca);
        String tipo = c.uf() != null ? "Estadual (" + c.uf() + ")" : "Liga nacional";
        HBox meta = Ui.linha(8, Imagens.bandeira(c.pais(), 12),
                Ui.rotulo(Campos.pais(db, c.pais()) + "  ·  " + tipo + "  ·  " + nivel + "ª de " + total + "  ·  " + clubes.size() + " clubes", "texto-medio"));
        VBox idBox = new VBox(4, nomeLinha, meta);
        HBox.setHgrow(idBox, Priority.ALWAYS);
        HBox cab = Ui.linha(16, trofeu, idBox);
        cab.getStyleClass().add("ed-topo");

        // ---------------- dados
        TextField nome = Campos.texto(c.nome(), "Nome da divisão");
        Spinner<Integer> nivelS = Campos.numero(1, Math.max(1, total), nivel);
        String fAtual = formatoAtual(est, id);
        String[] formato = {fAtual};
        List<String> opcoes = nova ? List.of(Edicao.FORMATO_TURNO, Edicao.FORMATO_RETURNO)
                : List.of(Edicao.FORMATO_REAL, Edicao.FORMATO_TURNO, Edicao.FORMATO_RETURNO);
        HBox formatoSeg = Ui.segmentos(opcoes, x -> switch (x) {
            case Edicao.FORMATO_REAL -> "Como no banco";
            case Edicao.FORMATO_TURNO -> "Turno único";
            default -> "Ida e volta";
        }, fAtual, x -> formato[0] = x);
        int sobemAtual = topo || f == null || f.promovidos == null ? 0 : f.promovidos;
        int caemAtual = fundo || f == null || f.rebaixados == null ? 0 : f.rebaixados;
        int maxAcesso = Math.max(0, clubes.size() - 1);
        Spinner<Integer> sobem = Campos.numero(0, Math.max(sobemAtual, Math.max(maxAcesso, 1)), sobemAtual);
        Spinner<Integer> caem = Campos.numero(0, Math.max(caemAtual, Math.max(maxAcesso, 1)), caemAtual);
        sobem.setDisable(topo);
        caem.setDisable(fundo);
        String dica;
        if (topo && fundo) dica = "É a única divisão desta pirâmide: ninguém sobe nem cai.";
        else if (topo) dica = "É a elite: ninguém sobe dela. Quem cai vai para a " + ordem.get(1).nome() + ".";
        else if (fundo) dica = "É a última divisão: ninguém cai dela. Quem sobe vai para a " + ordem.get(nivel - 2).nome() + ".";
        else dica = "Quem sobe vai para a " + ordem.get(nivel - 2).nome() + "; quem cai vai para a " + ordem.get(nivel).nome()
                + ". A divisão vizinha acompanha o número automaticamente.";
        Label dicaL = Ui.paragrafo(dica, "texto-suave");
        Label formatoInfo = Ui.paragrafo(Edicao.FORMATO_REAL.equals(fAtual) ? "Formato do banco: " + descreverFormato(f) + "." : "Pontos corridos: todos contra todos, quem somar mais pontos é campeão.",
                "texto-suave");

        Label erro = Campos.erro();
        Button aplicar = Ui.botao("Aplicar alterações", () -> {
            String n = nome.getText().trim();
            if (n.isEmpty()) {
                Campos.mostrarErro(erro, "A divisão precisa de um nome.");
                return;
            }
            int s = Campos.valor(sobem), k = Campos.valor(caem), nv = Campos.valor(nivelS);
            if (!topo && s >= clubes.size() && clubes.size() > 0 || !fundo && k >= clubes.size() && clubes.size() > 0) {
                Campos.mostrarErro(erro, "Sobem e caem precisam ser menores que o número de clubes (" + clubes.size() + ").");
                return;
            }
            Campos.mostrarErro(erro, null);
            boolean mudouNome = !n.equals(c.nome()), mudouFormato = !Objects.equals(formato[0], fAtual);
            if (mudouNome || mudouFormato) {
                Db.Competicao orig = est.base.competicoes.get(id);
                est.mudar("editar " + n, e -> {
                    Edicao.DivisaoEd d = EstadoEditor.garantirDivisao(e, id);
                    d.nome = d.novo || orig == null || !n.equals(orig.nome()) ? n : null;
                    d.formato = d.novo ? formato[0] : Edicao.FORMATO_REAL.equals(formato[0]) ? null : formato[0];
                });
            }
            if (!topo && s != sobemAtual || !fundo && k != caemAtual)
                est.definirAcesso(id, topo || s == sobemAtual ? null : s, fundo || k == caemAtual ? null : k);
            if (nv != nivel) est.definirNivel(id, nv);
        }, "primario");
        aplicar.setDefaultButton(true);
        HBox botoes = Ui.linha(8, aplicar);
        if (editada) botoes.getChildren().add(Ui.botao("Desfazer edições desta divisão", () -> est.reverterDivisao(id), "fantasma"));
        botoes.getChildren().add(Ui.espaco());
        botoes.getChildren().add(Ui.botao("Excluir divisão", () -> {
            String txt = nova ? "Excluir a divisão " + c.nome() + "?" : "Tirar a " + c.nome() + " do jogo? Os " + clubes.size()
                    + " clubes dela ficam sem divisão (dá para colocá-los em outra).";
            if (Ui.confirmar("Excluir divisão", txt + " Dá para desfazer com Ctrl+Z.")) {
                est.excluirDivisao(id);
                selecionado = null;
            }
        }, "perigo"));
        VBox dados = Campos.secao("Dados da divisão", null,
                Campos.grade(3, Campos.campo("Nome", nome), Campos.campo("Nível (1 = elite)", nivelS), Campos.campo("Formato", formatoSeg),
                        Campos.campo("Sobem para a de cima", sobem), Campos.campo("Caem para a de baixo", caem)),
                formatoInfo, dicaL, erro, botoes);

        // ---------------- clubes
        Button adicionar = Ui.botao("+ Adicionar clube…", () -> Campos.escolherClube(est, "Adicionar clube à " + c.nome(), c.pais(), null)
                .ifPresent(cl -> {
                    if (clubes.contains(cl)) return;
                    est.moverClube(cl, chave, id);
                }), "");
        Button criar = Ui.botao("+ Criar clube aqui", () -> tela.clubes().novoClube(id), "fantasma");
        VBox linhas = new VBox(2);
        linhas.getStyleClass().add("ed-elenco");
        if (clubes.isEmpty()) linhas.getChildren().add(Ui.paragrafo("Nenhum clube ainda. Uma divisão precisa de pelo menos 2 clubes: "
                + "adicione clubes que já existem ou crie clubes novos aqui.", "texto-suave"));
        List<String> ordemClubes = new ArrayList<>(clubes);
        ordemClubes.sort(Comparator.comparingInt((String x) -> -forcaClube(est, x)));
        for (String cl : ordemClubes) linhas.getChildren().add(linhaClube(est, cl, chave));
        VBox secClubes = Campos.secao("Clubes em " + br.futebas.Balanceamento.ANO_INICIAL + " (" + clubes.size() + ")", Ui.linha(8, adicionar, criar), linhas);

        VBox v = new VBox(14, cab, dados, secClubes);
        v.getStyleClass().add("ed-form");
        return v;
    }

    private Node linhaClube(EstadoEditor est, String cl, String chave) {
        Db.Clube c = est.db().clubes.get(cl);
        if (c == null) return Ui.rotulo(cl, "texto-suave");
        Label n = Ui.link(c.nome(), () -> tela.abrirClube(cl), "");
        n.setMinWidth(0);
        HBox.setHgrow(n, Priority.ALWAYS);
        n.setMaxWidth(Double.MAX_VALUE);
        HBox h = Ui.linha(10, Campos.escudo(c, 22), n);
        Node m = Campos.marca(est.clubeNovo(cl), est.clubeEditado(cl));
        if (m != null) h.getChildren().add(m);
        h.getChildren().add(Ui.espaco());
        int f = forcaClube(est, cl);
        if (f > 0) h.getChildren().add(Ui.forca(f));
        Button mover = Ui.botao("Mover…", () -> Campos.escolherDivisao(est, "Mover " + c.nome() + " para", chave, selecionado, true)
                .ifPresent(d -> {
                    if (!d.equals(selecionado)) est.moverClube(cl, chave, d.isEmpty() ? null : d);
                }), "ed-mini");
        Button tirar = Ui.botao("Tirar", () -> est.moverClube(cl, chave, null), "ed-mini", "fantasma");
        tirar.setTooltip(new javafx.scene.control.Tooltip("O clube fica sem divisão (pode voltar depois)"));
        h.getChildren().addAll(mover, tirar);
        h.getStyleClass().add("ed-linha");
        return h;
    }

    /** Força média dos 18 melhores do elenco (0 se não tiver jogadores). */
    static int forcaClube(EstadoEditor est, String clubeId) {
        List<Integer> f = new ArrayList<>();
        for (int j : est.elenco(clubeId)) f.add(est.db().jogadores.get(j).forca());
        if (f.isEmpty()) return 0;
        f.sort(Comparator.reverseOrder());
        double t = 0;
        int n = Math.min(18, f.size());
        for (int i = 0; i < n; i++) t += f.get(i);
        return (int) Math.round(t / n);
    }

    // ------------------------------------------------------------------ nova divisão
    void novaDivisao() {
        EstadoEditor est = tela.estado();
        BancoMundo db = est.db();
        TextField nome = Campos.texto(null, "Ex.: Série E");
        String[] tipo = {"nacional"};
        ComboBox<String> uf = new ComboBox<>();
        uf.getItems().setAll(Campos.ufs(db));
        uf.getSelectionModel().select("SP");
        uf.setMaxWidth(Double.MAX_VALUE);
        Spinner<Integer> nivel = Campos.numero(1, 99, 1);
        Button paisB = Campos.botaoPais(db, pais, null);
        HBox tipoSeg = Ui.segmentos(List.of("nacional", "estadual"), x -> x.equals("nacional") ? "Liga nacional" : "Estadual", "nacional", x -> {
            tipo[0] = x;
            atualizarNovo(est, paisB, tipo[0], uf, nivel);
        });
        VBox campoUf = Campos.campo("Estado", uf);
        String[] formato = {Edicao.FORMATO_RETURNO};
        HBox formatoSeg = Ui.segmentos(List.of(Edicao.FORMATO_RETURNO, Edicao.FORMATO_TURNO), x -> x.equals(Edicao.FORMATO_TURNO) ? "Turno único" : "Ida e volta",
                Edicao.FORMATO_RETURNO, x -> formato[0] = x);
        Label nivelDica = Ui.rotulo("", "texto-suave");
        nivel.getProperties().put("dica", nivelDica);
        paisB.setOnAction(e -> Campos.escolherPais(db, Campos.paisDe(paisB)).ifPresent(p -> {
            paisB.setUserData(p);
            paisB.setText(null);
            paisB.setGraphic(Ui.linha(8, Imagens.bandeira(p, 13), Ui.rotulo(Campos.pais(db, p))));
            atualizarNovo(est, paisB, tipo[0], uf, nivel);
        }));
        uf.valueProperty().addListener((o, a, b) -> atualizarNovo(est, paisB, tipo[0], uf, nivel));
        VBox campoTipo = Campos.campo("Tipo", tipoSeg);
        campoTipo.getProperties().put("uf", campoUf);
        uf.getProperties().put("campoTipo", campoTipo);
        atualizarNovo(est, paisB, tipo[0], uf, nivel);
        Label erro = Campos.erro();
        VBox v = new VBox(12, Campos.grade(2, Campos.campo("Nome", nome), Campos.campo("País", paisB), campoTipo, campoUf,
                Campos.campo("Nível (1 = elite)", nivel), Campos.campo("Formato", formatoSeg)), nivelDica,
                Ui.paragrafo("Depois de criar, adicione os clubes (pelo menos 2). Quem sobe e quem cai com as vizinhas começa em 2.", "texto-suave"), erro);
        v.setPrefWidth(560);
        while (true) {
            int r = Campos.modal("Nova divisão", v, x -> javafx.application.Platform.runLater(nome::requestFocus), "Criar divisão", "Cancelar");
            if (r != 0) return;
            String n = nome.getText().trim();
            String p = Campos.paisDe(paisB);
            if (n.isEmpty()) {
                Campos.mostrarErro(erro, "Dê um nome à divisão.");
                continue;
            }
            if (p == null) {
                Campos.mostrarErro(erro, "Escolha o país.");
                continue;
            }
            boolean est2 = "estadual".equals(tipo[0]) && "BRA".equals(p);
            String id = est.criarDivisao(n, est2 ? "estadual" : "nacional", p, est2 ? uf.getValue() : null, Campos.valor(nivel), formato[0]);
            selecionar(id);
            tela.abrirDivisao(id);
            return;
        }
    }

    /** Estadual só existe no Brasil; o nível sugerido é o último + 1. */
    private void atualizarNovo(EstadoEditor est, Button paisB, String tipo, ComboBox<String> uf, Spinner<Integer> nivel) {
        String p = Campos.paisDe(paisB);
        boolean bra = "BRA".equals(p);
        VBox campoTipo = (VBox) uf.getProperties().get("campoTipo");
        if (campoTipo != null) {
            campoTipo.setDisable(!bra);
            VBox campoUf = (VBox) campoTipo.getProperties().get("uf");
            boolean mostraUf = bra && "estadual".equals(tipo);
            campoUf.setVisible(mostraUf);
        }
        boolean estadual = bra && "estadual".equals(tipo);
        String chave = AplicadorEdicao.piramide(estadual ? "estadual" : "nacional", p == null ? pais : p, estadual ? uf.getValue() : null);
        int n = est.divisoes(chave).size();
        nivel.getValueFactory().setValue(n + 1);
        if (nivel.getValueFactory() instanceof javafx.scene.control.SpinnerValueFactory.IntegerSpinnerValueFactory iv) iv.setMax(n + 1);
        Label dica = (Label) nivel.getProperties().get("dica");
        if (dica != null) dica.setText(n == 0 ? "Será a primeira divisão desta pirâmide." :
                "Esta pirâmide tem " + n + (n == 1 ? " divisão" : " divisões") + ". No nível " + (n + 1) + " ela fica embaixo de todas; "
                        + "num nível menor, as de baixo descem um degrau.");
    }
}
