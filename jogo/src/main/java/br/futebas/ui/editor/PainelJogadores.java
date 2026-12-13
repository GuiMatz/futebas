package br.futebas.ui.editor;

import br.futebas.dados.BancoMundo;
import br.futebas.dados.Db;
import br.futebas.editor.AplicadorEdicao;
import br.futebas.editor.Edicao;
import br.futebas.editor.EstadoEditor;
import br.futebas.mundo.Caracteristica;
import br.futebas.mundo.Posicao;
import br.futebas.ui.comp.Foto;
import br.futebas.ui.comp.Imagens;
import br.futebas.ui.comp.Ui;
import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Aba Jogadores: busca por nome (ou pelo clube) à esquerda; ficha editável à direita. */
final class PainelJogadores implements TelaEditor.Painel {
    static final List<String> CARACTERISTICAS = List.of("finalizacao", "velocidade", "drible", "passe", "cruzamento", "cabeceio", "marcacao",
            "desarme", "armacao", "lancamento", "chute_de_longe", "cobranca_de_falta", "penalti", "resistencia", "forca_fisica", "lideranca",
            "posicionamento", "visao_de_jogo", "colocacao", "reflexo", "saida_do_gol", "defesa_de_penalti");
    static final int LIMITE = 300;

    private final TelaEditor tela;
    private final HBox raiz = new HBox();
    private final TextField busca = Campos.texto(null, "Buscar jogador pelo nome");
    private final Button filtroClube = new Button();
    private final Button limparClube = new Button("✕");
    private final CheckBox soMeus = new CheckBox("Só criados ou editados");
    private final ListView<Integer> lista = new ListView<>();
    private final Label contagem = Ui.rotulo("", "item-escolha-meta");
    private final StackPane formArea = new StackPane();
    private final PauseTransition espera = new PauseTransition(Duration.millis(220));
    private String clube;
    private Integer selecionado;
    private boolean recarregando;

    /** Nomes sem acento do banco (uma vez por banco): a busca não normaliza 195 mil nomes a cada tecla. */
    private static BancoMundo indexado;
    private static int[] ids;
    private static String[] normas;

    PainelJogadores(TelaEditor tela) {
        this.tela = tela;
        filtroClube.getStyleClass().add("ed-seletor");
        filtroClube.setMaxWidth(Double.MAX_VALUE);
        filtroClube.setAlignment(Pos.CENTER_LEFT);
        filtroClube.setOnAction(e -> Campos.escolherClube(tela.estado(), "Filtrar por clube", null, clube).ifPresent(this::filtrarClube));
        limparClube.getStyleClass().add("fantasma");
        limparClube.setOnAction(e -> filtrarClube(null));
        limparClube.setTooltip(new javafx.scene.control.Tooltip("Todos os clubes"));
        HBox.setHgrow(filtroClube, Priority.ALWAYS);
        mostrarFiltro();
        espera.setOnFinished(e -> recarregar());
        busca.textProperty().addListener((o, a, b) -> espera.playFromStart());
        soMeus.selectedProperty().addListener((o, a, b) -> recarregar());
        lista.setCellFactory(x -> new ListCell<>() {
            @Override
            protected void updateItem(Integer id, boolean vazio) {
                super.updateItem(id, vazio);
                setText(null);
                setGraphic(vazio || id == null ? null : linha(id));
            }
        });
        lista.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
            if (recarregando || b == null) return;
            selecionado = b;
            mostrarFormulario();
        });
        Button novo = Ui.botao("+ Novo jogador", () -> novoJogador(clube), "primario");
        novo.setMaxWidth(Double.MAX_VALUE);
        HBox titulo = Ui.linha(8, Ui.rotulo("Jogadores", "coluna-titulo"), Ui.espaco(), contagem);
        VBox col = new VBox(8, titulo, busca, Ui.linha(6, filtroClube, limparClube), soMeus, lista, novo);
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
        recarregar();
        mostrarFormulario();
    }

    void selecionar(int id) {
        Db.Jogador j = tela.estado().db().jogadores.get(id);
        selecionado = id;
        if (j != null && j.clubeId() != null) {
            clube = j.clubeId();
            busca.setText("");
            mostrarFiltro();
        }
    }

    private void filtrarClube(String id) {
        clube = id;
        mostrarFiltro();
        recarregar();
    }

    private void mostrarFiltro() {
        Db.Clube c = clube == null ? null : tela.estado().db().clubes.get(clube);
        if (c == null) {
            filtroClube.setGraphic(null);
            filtroClube.setText("Clube: todos");
        } else {
            filtroClube.setText(null);
            filtroClube.setGraphic(Ui.linha(8, Campos.escudo(c, 16), Ui.rotulo(c.nome())));
        }
        limparClube.setVisible(c != null);
        limparClube.setManaged(c != null);
    }

    private static synchronized void indexar(BancoMundo base) {
        if (indexado == base) return;
        int n = base.jogadores.size(), i = 0;
        int[] is = new int[n];
        String[] ns = new String[n];
        for (Db.Jogador j : base.jogadores.values()) {
            is[i] = j.id();
            ns[i] = Campos.norm(j.nome()) + " | " + Campos.norm(j.nomeConhecido());
            i++;
        }
        ids = is;
        normas = ns;
        indexado = base;
    }

    private void recarregar() {
        EstadoEditor est = tela.estado();
        BancoMundo db = est.db();
        String q = Campos.norm(busca.getText());
        Set<Integer> r = new LinkedHashSet<>();
        boolean precisaBusca = clube == null && !soMeus.isSelected();
        if (soMeus.isSelected()) {
            for (Edicao.JogadorEd j : est.edicao().jogadores) {
                Db.Jogador d = db.jogadores.get(j.id);
                if (d != null && (clube == null || clube.equals(d.clubeId())) && casa(d, q)) r.add(j.id);
            }
        } else if (clube != null) {
            for (int id : est.elenco(clube)) if (casa(db.jogadores.get(id), q)) r.add(id);
        } else if (q.length() >= 2) {
            // criados e editados primeiro, depois o banco
            for (Edicao.JogadorEd j : est.edicao().jogadores) {
                Db.Jogador d = db.jogadores.get(j.id);
                if (d != null && casa(d, q)) r.add(j.id);
            }
            indexar(est.base);
            for (int i = 0; i < ids.length && r.size() < LIMITE; i++) {
                if (!normas[i].contains(q)) continue;
                Db.Jogador d = db.jogadores.get(ids[i]);
                if (d != null && (!est.jogadorEditado(ids[i]) || casa(d, q))) r.add(ids[i]);
            }
        }
        List<Integer> l = new ArrayList<>(r);
        if (clube != null) l.sort(Comparator.comparingInt((Integer id) -> Posicao.de(db.jogadores.get(id).posicao()).ordinal())
                .thenComparingInt(id -> -db.jogadores.get(id).forca()));
        else if (!soMeus.isSelected()) l.sort(Comparator.comparingInt((Integer id) -> -db.jogadores.get(id).forca()));
        if (l.size() > LIMITE) l = l.subList(0, LIMITE);
        recarregando = true;
        try {
            lista.getItems().setAll(l);
            if (selecionado != null && l.contains(selecionado)) {
                lista.getSelectionModel().select(selecionado);
                lista.scrollTo(Math.max(0, l.indexOf(selecionado) - 3));
            } else lista.getSelectionModel().clearSelection();
        } finally {
            recarregando = false;
        }
        if (precisaBusca && q.length() < 2) {
            contagem.setText("");
            lista.setPlaceholder(Ui.paragrafo("Digite pelo menos 2 letras do nome, ou escolha um clube.", "texto-suave"));
        } else {
            contagem.setText(l.size() >= LIMITE ? "os " + LIMITE + " primeiros" : l.size() + (l.size() == 1 ? " jogador" : " jogadores"));
            lista.setPlaceholder(Ui.rotulo("Nenhum jogador encontrado.", "texto-suave"));
        }
    }

    private static boolean casa(Db.Jogador d, String q) {
        if (d == null) return false;
        if (q.isEmpty()) return true;
        return Campos.norm(d.nome()).contains(q) || Campos.norm(d.nomeConhecido()).contains(q);
    }

    private Node linha(int id) {
        EstadoEditor est = tela.estado();
        Db.Jogador j = est.db().jogadores.get(id);
        if (j == null) return null;
        Db.Clube c = j.clubeId() == null ? null : est.db().clubes.get(j.clubeId());
        Label n = Ui.rotulo(j.nomeExibicao());
        n.setMinWidth(0);
        String meta = (c == null ? "Sem clube" : c.nome()) + "  ·  " + (AplicadorEdicao.ANO - j.anoNascimento()) + " anos";
        VBox t = new VBox(0, n, Ui.rotulo(meta, "item-escolha-meta"));
        t.setMinWidth(0);
        HBox.setHgrow(t, Priority.ALWAYS);
        HBox h = Ui.linha(8, Ui.pos(Posicao.de(j.posicao())), t);
        Node m = Campos.marca(est.jogadorNovo(id), est.jogadorEditado(id));
        if (m != null) h.getChildren().add(m);
        h.getChildren().add(Ui.forca(j.forca()));
        return h;
    }

    // ------------------------------------------------------------------ formulário
    private void mostrarFormulario() {
        EstadoEditor est = tela.estado();
        Db.Jogador j = selecionado == null ? null : est.db().jogadores.get(selecionado);
        if (j == null) {
            VBox v = Ui.vazio("Busque um jogador pelo nome (ou escolha um clube) para editar, ou crie um jogador novo.",
                    "+ Novo jogador", () -> novoJogador(clube));
            v.setAlignment(Pos.CENTER);
            formArea.getChildren().setAll(v);
            return;
        }
        ScrollPane sp = Ui.rolar(formulario(est, j));
        sp.getStyleClass().add("ed-form-rolagem");
        formArea.getChildren().setAll(sp);
    }

    private Node formulario(EstadoEditor est, Db.Jogador j) {
        BancoMundo db = est.db();
        Db.Jogador orig = est.base.jogadores.get(j.id());
        boolean novo = est.jogadorNovo(j.id());
        Db.Clube c = j.clubeId() == null ? null : db.clubes.get(j.clubeId());

        // ---------------- topo
        Node foto = Foto.de(j.fotoPng(), j.id(), 66, 82);
        HBox nomeLinha = Ui.linha(10, Ui.rotulo(j.nomeExibicao(), "titulo-tela"));
        Node marca = Campos.marca(novo, est.jogadorEditado(j.id()));
        if (marca != null) nomeLinha.getChildren().add(marca);
        HBox meta = Ui.linha(8, Ui.pos(Posicao.de(j.posicao())), Imagens.bandeira(j.pais(), 12),
                Ui.rotulo(Campos.pais(db, j.pais()) + "  ·  " + (AplicadorEdicao.ANO - j.anoNascimento()) + " anos", "texto-medio"));
        VBox id = new VBox(4, nomeLinha, meta);
        HBox.setHgrow(id, Priority.ALWAYS);
        VBox forcaBox = new VBox(0, Ui.forcaGrande(j.forca(), "numero-grande"), Ui.rotulo("força", "texto-pequeno"));
        forcaBox.setAlignment(Pos.CENTER);
        HBox topo = Ui.linha(16, foto, id, forcaBox);
        topo.getStyleClass().add("ed-topo");

        // ---------------- clube
        Node clubeLinha;
        if (c == null) clubeLinha = Ui.rotulo("Sem clube (passe livre)", "texto-medio");
        else {
            Label nc = Ui.link(c.nome(), () -> tela.abrirClube(c.id()), "texto-forte");
            clubeLinha = Ui.linha(10, Campos.escudo(c, 28), nc, Ui.rotulo(Campos.nomeDivisao(db, est.divisaoNacional(c.id())), "texto-suave"));
        }
        HBox.setHgrow(clubeLinha, Priority.ALWAYS);
        Button trocar = Ui.botao("Trocar de clube…", () -> Campos.escolherClube(est, "Novo clube de " + j.nomeExibicao(),
                null, j.clubeId()).ifPresent(cl -> est.moverJogador(j.id(), cl)), "");
        Button livre = Ui.botao("Deixar sem clube", () -> est.moverJogador(j.id(), null), "fantasma");
        livre.setDisable(c == null);
        VBox secClube = Campos.secao("Clube", null, Ui.linha(10, clubeLinha, Ui.espaco(), trocar, livre));

        // ---------------- dados
        TextField nome = Campos.texto(j.nome(), "Nome completo");
        TextField conhecido = Campos.texto(j.nomeConhecido(), "Como aparece no jogo");
        Button paisB = Campos.botaoPais(db, j.pais(), null);
        ComboBox<Posicao> pos = new ComboBox<>();
        pos.getItems().setAll(Posicao.values());
        pos.getSelectionModel().select(Posicao.de(j.posicao()));
        pos.setCellFactory(x -> celulaPos());
        pos.setButtonCell(celulaPos());
        pos.setMaxWidth(Double.MAX_VALUE);
        Spinner<Integer> ano = Campos.numero(AplicadorEdicao.ANO - AplicadorEdicao.IDADE_MAX, AplicadorEdicao.ANO - AplicadorEdicao.IDADE_MIN, j.anoNascimento());
        String[] pe = {j.pe() == null ? "D" : j.pe()};
        HBox peSeg = Ui.segmentos(List.of("D", "E", "A"), x -> x.equals("D") ? "Direito" : x.equals("E") ? "Esquerdo" : "Ambos", pe[0], x -> pe[0] = x);
        Spinner<Integer> forca = Campos.numero(1, 99, j.forca());
        Spinner<Integer> pot = Campos.numero(1, 99, j.potencial());

        FlowPane secs = new FlowPane(6, 6);
        List<ToggleButton> secBotoes = new ArrayList<>();
        for (Posicao p : Posicao.values()) {
            ToggleButton b = new ToggleButton(p.name());
            b.setUserData(p.name());
            b.setSelected(j.posicoesSec().contains(p.name()));
            b.setTooltip(new javafx.scene.control.Tooltip(p.nome));
            b.getStyleClass().add("ed-chip");
            b.setFocusTraversable(false);
            secBotoes.add(b);
            secs.getChildren().add(b);
        }
        Runnable travar = () -> {
            for (ToggleButton b : secBotoes) {
                boolean principal = pos.getValue() != null && pos.getValue().name().equals(b.getUserData());
                b.setDisable(principal);
                if (principal) b.setSelected(false);
            }
        };
        pos.valueProperty().addListener((o, a, b) -> travar.run());
        travar.run();

        FlowPane cars = new FlowPane(6, 6);
        List<ToggleButton> carBotoes = new ArrayList<>();
        List<String> doJogador = new ArrayList<>(j.caracteristicas());
        for (String k : CARACTERISTICAS) {
            ToggleButton b = new ToggleButton(Caracteristica.nome(k));
            b.setUserData(k);
            b.setSelected(doJogador.contains(k));
            b.getStyleClass().add("ed-chip");
            b.setFocusTraversable(false);
            b.setOnAction(e -> {
                // no máximo 2: a terceira desmarca a mais antiga
                if (b.isSelected()) {
                    doJogador.remove(k);
                    doJogador.add(k);
                    while (doJogador.size() > 2) {
                        String saiu = doJogador.remove(0);
                        for (ToggleButton x : carBotoes) if (saiu.equals(x.getUserData())) x.setSelected(false);
                    }
                } else doJogador.remove(k);
            });
            carBotoes.add(b);
            cars.getChildren().add(b);
        }

        Label erro = Campos.erro();
        Node grade = Campos.grade(3,
                Campos.campo("Nome completo", nome), Campos.campo("Nome no jogo", conhecido), Campos.campo("Nacionalidade", paisB),
                Campos.campo("Posição", pos), Campos.campo("Ano de nascimento", ano), Campos.campo("Pé preferido", peSeg),
                Campos.campo("Força (1–99)", forca), Campos.campo("Potencial (1–99)", pot));
        Button aplicar = Ui.botao("Aplicar alterações", () -> {
            String n = nome.getText().trim();
            if (n.isEmpty()) {
                Campos.mostrarErro(erro, "O jogador precisa de um nome.");
                return;
            }
            int f = Campos.valor(forca), p = Campos.valor(pot), a = Campos.valor(ano);
            if (p < f) {
                Campos.mostrarErro(erro, "O potencial não pode ser menor que a força (" + f + ").");
                return;
            }
            Campos.mostrarErro(erro, null);
            String k = conhecido.getText().trim().isEmpty() ? n : conhecido.getText().trim();
            String ps = pos.getValue() == null ? j.posicao() : pos.getValue().name();
            List<String> sec = new ArrayList<>();
            for (ToggleButton b : secBotoes) if (b.isSelected() && !b.isDisabled()) sec.add((String) b.getUserData());
            List<String> car = new ArrayList<>(doJogador);
            String pa = Campos.paisDe(paisB);
            est.mudar("editar " + k, e -> {
                Edicao.JogadorEd x = EstadoEditor.garantirJogador(e, j.id());
                boolean nv = x.novo;
                x.nome = dif(n, orig == null ? null : orig.nome(), nv);
                x.nomeConhecido = dif(k, orig == null ? null : orig.nomeConhecido(), nv);
                x.pais = dif(pa, orig == null ? null : orig.pais(), nv);
                x.posicao = dif(ps, orig == null ? null : orig.posicao(), nv);
                x.anoNascimento = dif(a, orig == null ? null : orig.anoNascimento(), nv);
                x.pe = dif(pe[0], orig == null ? null : orig.pe(), nv);
                x.forca = dif(f, orig == null ? null : orig.forca(), nv);
                x.potencial = dif(p, orig == null ? null : orig.potencial(), nv);
                x.posicoesSec = dif(sec, orig == null ? null : orig.posicoesSec(), nv);
                x.caracteristicas = dif(car, orig == null ? null : orig.caracteristicas(), nv);
            });
        }, "primario");
        aplicar.setDefaultButton(true);
        HBox botoes = Ui.linha(8, aplicar);
        if (novo) botoes.getChildren().add(Ui.botao("Excluir jogador", () -> {
            if (Ui.confirmar("Excluir jogador", "Excluir " + j.nomeExibicao() + "? (dá para desfazer)")) {
                est.excluirJogador(j.id());
                selecionado = null;
            }
        }, "perigo"));
        else if (est.jogadorEditado(j.id()))
            botoes.getChildren().add(Ui.botao("Desfazer edições deste jogador", () -> est.reverterJogador(j.id()), "fantasma"));
        VBox dados = Campos.secao("Dados do jogador", null, grade,
                Campos.campo("Posições secundárias", secs),
                Campos.campo("Características (até 2)", cars), erro, botoes);

        VBox v = new VBox(14, topo, secClube, dados);
        v.getStyleClass().add("ed-form");
        return v;
    }

    private static ListCell<Posicao> celulaPos() {
        return new ListCell<>() {
            @Override
            protected void updateItem(Posicao p, boolean vazio) {
                super.updateItem(p, vazio);
                setText(vazio || p == null ? null : p.name() + "  ·  " + p.nome);
            }
        };
    }

    private static <T> T dif(T valor, T doBanco, boolean novo) {
        if (novo) return valor;
        return Objects.equals(valor, doBanco) ? null : valor;
    }

    // ------------------------------------------------------------------ novo jogador
    /** Diálogo do jogador novo; {@code clubeIni} já escolhido (ou null = sem clube). */
    void novoJogador(String clubeIni) {
        EstadoEditor est = tela.estado();
        BancoMundo db = est.db();
        Db.Clube ci = clubeIni == null ? null : db.clubes.get(clubeIni);
        TextField nome = Campos.texto(null, "Ex.: João da Silva");
        ComboBox<Posicao> pos = new ComboBox<>();
        pos.getItems().setAll(Posicao.values());
        pos.getSelectionModel().select(Posicao.CA);
        pos.setCellFactory(x -> celulaPos());
        pos.setButtonCell(celulaPos());
        pos.setMaxWidth(Double.MAX_VALUE);
        Spinner<Integer> ano = Campos.numero(AplicadorEdicao.ANO - AplicadorEdicao.IDADE_MAX, AplicadorEdicao.ANO - AplicadorEdicao.IDADE_MIN, 2002);
        Button paisB = Campos.botaoPais(db, ci != null ? ci.pais() : "BRA", null);
        int fIni = 65;
        if (ci != null) {
            double s = 0;
            int n = 0;
            for (int x : est.elenco(ci.id())) {
                s += db.jogadores.get(x).forca();
                n++;
            }
            if (n > 0) fIni = (int) Math.round(s / n);
        }
        Spinner<Integer> forca = Campos.numero(1, 99, fIni);
        String[] cl = {clubeIni};
        Button clubeB = new Button();
        clubeB.getStyleClass().add("ed-seletor");
        clubeB.setMaxWidth(Double.MAX_VALUE);
        clubeB.setAlignment(Pos.CENTER_LEFT);
        Runnable mostrarClube = () -> {
            Db.Clube c = cl[0] == null ? null : db.clubes.get(cl[0]);
            clubeB.setText(c == null ? "Sem clube" : null);
            clubeB.setGraphic(c == null ? null : Ui.linha(8, Campos.escudo(c, 16), Ui.rotulo(c.nome())));
        };
        mostrarClube.run();
        clubeB.setOnAction(e -> Campos.escolherClube(est, "Clube do jogador", null, cl[0]).ifPresent(x -> {
            cl[0] = x;
            mostrarClube.run();
        }));
        Label erro = Campos.erro();
        VBox v = new VBox(12, Campos.grade(2, Campos.campo("Nome", nome), Campos.campo("Posição", pos),
                Campos.campo("Ano de nascimento", ano), Campos.campo("Nacionalidade", paisB),
                Campos.campo("Força (1–99)", forca), Campos.campo("Clube", clubeB)),
                Ui.rotulo("Sem foto: o jogo mostra a silhueta.", "texto-suave"), erro);
        v.setPrefWidth(520);
        while (true) {
            int r = Campos.modal("Novo jogador", v, x -> javafx.application.Platform.runLater(nome::requestFocus), "Criar jogador", "Cancelar");
            if (r != 0) return;
            String n = nome.getText().trim();
            if (n.isEmpty()) {
                Campos.mostrarErro(erro, "Dê um nome ao jogador.");
                continue;
            }
            int id = est.criarJogador(n, Campos.paisDe(paisB), pos.getValue() == null ? "MC" : pos.getValue().name(), Campos.valor(ano),
                    Campos.valor(forca), cl[0]);
            tela.abrirJogador(id);
            return;
        }
    }
}
