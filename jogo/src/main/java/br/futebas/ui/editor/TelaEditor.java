package br.futebas.ui.editor;

import br.futebas.dados.BancoMundo;
import br.futebas.editor.Edicao;
import br.futebas.editor.EstadoEditor;
import br.futebas.ui.App;
import br.futebas.ui.Sessao;
import br.futebas.ui.Tela;
import br.futebas.ui.comp.Ui;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Editor (menu inicial): cria e edita clubes, jogadores e divisões por cima do banco, sem mexer
 * nele. Abas no topo (Clubes | Jogadores | Divisões), lista com busca à esquerda e o formulário à
 * direita; Desfazer, Descartar e Salvar no cabeçalho; embaixo, se a edição está pronta para um
 * jogo novo (ou o que falta corrigir). A edição vale para os jogos NOVOS que a escolherem.
 */
public final class TelaEditor implements Tela {
    static final String CLUBES = "Clubes", JOGADORES = "Jogadores", DIVISOES = "Divisões";

    /** Uma aba do Editor. */
    interface Painel {
        Node raiz();

        /** A edição mudou (ou outra foi aberta): refaz lista e formulário mantendo a escolha. */
        void atualizar();
    }

    private final BorderPane raiz = new BorderPane();
    private EstadoEditor estado;
    private final StackPane corpo = new StackPane();
    private final Label sub;
    private final Button desfazer = new Button("Desfazer"), descartar = new Button("Descartar"), salvar = new Button("Salvar");
    private final ComboBox<String> edicoes = new ComboBox<>();
    private final HBox abas = new HBox();
    private final HBox status = new HBox(10);
    private PainelClubes pClubes;
    private PainelJogadores pJogadores;
    private PainelDivisoes pDivisoes;
    private String aba = CLUBES;
    private boolean trocandoEdicao;

    /** Linha do menu inicial: quantas edições salvas (ou nada). */
    public static String resumoMenu() {
        int n = Edicao.salvas().size();
        return n == 0 ? null : n == 1 ? "1 edição salva" : n + " edições salvas";
    }

    public TelaEditor() {
        raiz.getStyleClass().add("ed-tela");
        Button voltar = Ui.botaoTecla("Voltar", "Esc", this::voltar);
        desfazer.setOnAction(e -> desfazer());
        descartar.setOnAction(e -> descartar());
        salvar.setOnAction(e -> salvar());
        salvar.getStyleClass().add("primario");
        for (Button b : List.of(desfazer, descartar, salvar)) {
            b.setFocusTraversable(false);
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        desfazer.setTooltip(new Tooltip("Desfaz a última alteração (Ctrl+Z)"));
        descartar.setTooltip(new Tooltip("Volta ao que está salvo no arquivo"));
        salvar.setTooltip(new Tooltip("Grava a edição (Ctrl+S)"));
        VBox cab = Ui.cabecalhoTela(null, "Editor", "Abrindo...", null, null, desfazer, descartar, salvar, voltar);
        sub = (Label) cab.lookup(".cab-meta");

        edicoes.setPrefWidth(220);
        edicoes.setFocusTraversable(false);
        edicoes.valueProperty().addListener((o, a, b) -> {
            if (!trocandoEdicao && b != null && a != null && !b.equals(a)) abrirEdicao(b, a);
        });
        Button nova = Ui.botao("Nova edição", this::novaEdicao, "fantasma");
        Button renomear = Ui.botao("Renomear", this::renomear, "fantasma");
        Button excluir = Ui.botao("Excluir edição", this::excluirEdicao, "fantasma");
        HBox barra = new HBox(10, abas, Ui.espaco(), Ui.rotulo("Edição", "ed-rotulo"), edicoes, nova, renomear, excluir);
        barra.setAlignment(Pos.CENTER_LEFT);
        barra.getStyleClass().add("ed-barra");
        raiz.setTop(new VBox(cab, barra));
        corpo.getStyleClass().add("ed-corpo");
        raiz.setCenter(corpo);
        status.getStyleClass().add("ed-status");
        status.setAlignment(Pos.CENTER_LEFT);
        raiz.setBottom(status);
        corpo.getChildren().setAll(Ui.vazio("Abrindo o banco de dados...", null, null));
    }

    @Override
    public Parent raiz() { return raiz; }

    @Override
    public void aoMostrar() {
        if (estado != null) return;
        App.atual().trabalhar("Abrindo o Editor...", () -> {
            BancoMundo base = Sessao.bancoBase();
            Sessao.usarBancoEditado(null);
            List<Path> salvas = Edicao.salvas();
            Path f = salvas.isEmpty() ? null : salvas.get(0);
            Edicao e;
            try {
                e = f == null ? EstadoEditor.nova() : Edicao.carregar(f);
            } catch (RuntimeException ex) {
                f = null;
                e = EstadoEditor.nova();
            }
            return new EstadoEditor(base, e, f);
        }, this::iniciar);
    }

    /** Começa com um estado pronto (também usado pelas ferramentas de captura). */
    public void iniciar(EstadoEditor est) {
        estado = est;
        pClubes = new PainelClubes(this);
        pJogadores = new PainelJogadores(this);
        pDivisoes = new PainelDivisoes(this);
        estado.aoMudar(this::atualizar);
        abrirAba(aba);
        atualizar();
    }

    EstadoEditor estado() { return estado; }

    // ------------------------------------------------------------------ abas
    void abrirAba(String nome) {
        aba = nome;
        abas.getChildren().setAll(Ui.segmentos(List.of(CLUBES, JOGADORES, DIVISOES), s -> s, aba, this::abrirAba));
        Painel p = painel();
        corpo.getChildren().setAll(p.raiz());
        p.atualizar();
    }

    private Painel painel() {
        return switch (aba) {
            case JOGADORES -> pJogadores;
            case DIVISOES -> pDivisoes;
            default -> pClubes;
        };
    }

    /** Abre o clube na aba Clubes. */
    public void abrirClube(String id) {
        pClubes.selecionar(id);
        abrirAba(CLUBES);
    }

    /** Abre o jogador na aba Jogadores. */
    public void abrirJogador(int id) {
        pJogadores.selecionar(id);
        abrirAba(JOGADORES);
    }

    /** Abre a divisão na aba Divisões. */
    public void abrirDivisao(String id) {
        pDivisoes.selecionar(id);
        abrirAba(DIVISOES);
    }

    /** Capturas: aba e escolha. */
    public void mostrar(String nomeAba) { abrirAba(nomeAba); }

    PainelJogadores jogadores() { return pJogadores; }

    PainelClubes clubes() { return pClubes; }

    // ------------------------------------------------------------------ estado e status
    private void atualizar() {
        if (estado == null) return;
        Edicao e = estado.edicao();
        int n = e.alteracoes();
        String salvo = estado.arquivo() == null ? "nunca salva" : estado.sujo() ? "alterações não salvas" : "salva";
        sub.setText(e.nome + "  ·  " + (n == 0 ? "nenhuma alteração" : n == 1 ? "1 item alterado" : n + " itens alterados") + "  ·  " + salvo);
        desfazer.setDisable(!estado.podeDesfazer());
        desfazer.setTooltip(new Tooltip(estado.proximoDesfazer() == null ? "Nada para desfazer" : "Desfazer: " + estado.proximoDesfazer() + " (Ctrl+Z)"));
        descartar.setDisable(!estado.sujo());
        salvar.setText(estado.sujo() || estado.arquivo() == null ? "Salvar" : "Salvo");
        listarEdicoes();
        atualizarStatus();
        if (corpo.getChildren().size() == 1 && corpo.getChildren().get(0) == painel().raiz()) painel().atualizar();
    }

    private void listarEdicoes() {
        trocandoEdicao = true;
        try {
            edicoes.getItems().clear();
            for (Path f : Edicao.salvas()) edicoes.getItems().add(Edicao.nomeDoArquivo(f));
            String atual = Edicao.nomeDeArquivo(estado.edicao().nome);
            if (!edicoes.getItems().contains(atual)) edicoes.getItems().add(0, atual);
            edicoes.getSelectionModel().select(atual);
        } finally {
            trocandoEdicao = false;
        }
    }

    private void atualizarStatus() {
        var r = estado.visao();
        status.getChildren().clear();
        Region ponto = new Region();
        ponto.getStyleClass().addAll("ed-ponto", r.ok() ? "ok" : "erro");
        Label txt;
        if (!r.ok()) {
            txt = Ui.rotulo((r.erros().size() == 1 ? "1 problema impede" : r.erros().size() + " problemas impedem") + " jogar com esta edição: "
                    + r.erros().get(0), "ed-status-erro");
        } else if (estado.edicao().vazia()) {
            txt = Ui.rotulo("Edição vazia: escolha um clube, jogador ou divisão para editar, ou crie um novo.", "ed-status-texto");
        } else {
            txt = Ui.rotulo("Pronta para jogar: escolha \"" + estado.edicao().nome + "\" em Novo jogo › Edição do Editor"
                    + (estado.sujo() || estado.arquivo() == null ? " (depois de salvar)." : "."), "ed-status-texto");
        }
        txt.setMinWidth(0);
        HBox.setHgrow(txt, Priority.ALWAYS);
        status.getChildren().addAll(ponto, txt);
        if (!r.avisos().isEmpty()) status.getChildren().add(Campos.tag(r.avisos().size() == 1 ? "1 aviso" : r.avisos().size() + " avisos", "ambar"));
        if (!r.erros().isEmpty() || !r.avisos().isEmpty()) status.getChildren().add(Ui.botao("Ver tudo", this::verProblemas, "fantasma"));
    }

    private void verProblemas() {
        var r = estado.visao();
        VBox v = new VBox(8);
        if (!r.erros().isEmpty()) {
            v.getChildren().add(Ui.rotulo("Problemas (precisam ser corrigidos)", "ed-rotulo"));
            for (String s : r.erros()) v.getChildren().add(Ui.paragrafo("•  " + s, "ed-status-erro"));
        }
        if (!r.avisos().isEmpty()) {
            v.getChildren().add(Ui.rotulo("Avisos (o jogo resolve sozinho)", "ed-rotulo"));
            for (String s : r.avisos()) v.getChildren().add(Ui.paragrafo("•  " + s, "texto-medio"));
        }
        v.setMaxWidth(560);
        javafx.scene.control.ScrollPane sp = Ui.rolar(v);
        sp.setPrefViewportHeight(Math.min(420, 40 + 34 * (r.erros().size() + r.avisos().size())));
        sp.setPrefViewportWidth(560);
        Ui.modal("Conferência da edição", sp, "OK");
    }

    // ------------------------------------------------------------------ ações do cabeçalho
    void desfazer() {
        if (estado == null) return;
        String o = estado.desfazer();
        if (o != null) App.atual().aviso("Desfeito: " + o);
    }

    boolean salvar() {
        if (estado == null) return false;
        try {
            Path destino = Edicao.arquivo(estado.edicao().nome);
            if (Files.exists(destino) && !destino.equals(estado.arquivo())) {
                if (!Ui.confirmar("Já existe uma edição com este nome", "Substituir a edição \"" + estado.edicao().nome + "\" que já está salva?")) return false;
            }
            estado.salvar();
            App.atual().aviso("Edição salva");
            return true;
        } catch (RuntimeException ex) {
            Ui.informar("Não deu para salvar", ex.getMessage());
            return false;
        }
    }

    private void descartar() {
        if (estado == null || !estado.sujo()) return;
        if (!Ui.confirmar("Descartar alterações", "Voltar ao que está salvo e perder as alterações desde o último \"Salvar\"?")) return;
        estado.descartar();
    }

    /** Pergunta o que fazer com as alterações não salvas. false = cancelar. */
    private boolean podeSair() {
        if (estado == null || !estado.sujo()) return true;
        Label l = Ui.paragrafo("A edição \"" + estado.edicao().nome + "\" tem alterações que não foram salvas.", "texto-medio");
        l.setMaxWidth(440);
        int r = Ui.modal("Salvar alterações?", l, "Salvar", "Não salvar", "Cancelar");
        if (r == 0) return salvar();
        return r == 1;
    }

    private void voltar() {
        if (!podeSair()) return;
        Sessao.usarBancoEditado(null);
        App.atual().irParaInicio();
    }

    private void abrirEdicao(String nome, String anterior) {
        if (!podeSair()) {
            listarEdicoes();
            return;
        }
        Path f = Edicao.arquivo(nome);
        if (!Files.exists(f)) {
            listarEdicoes();
            return;
        }
        try {
            estado.abrir(Edicao.carregar(f), f);
        } catch (RuntimeException ex) {
            Ui.informar("Não deu para abrir", ex.getMessage());
            listarEdicoes();
        }
    }

    private void novaEdicao() {
        if (!podeSair()) return;
        Ui.perguntar("Nova edição", "Nome da edição", EstadoEditor.nova().nome).ifPresent(n -> {
            Edicao e = new Edicao();
            e.nome = Edicao.nomeDeArquivo(n);
            if (Files.exists(Edicao.arquivo(e.nome))) {
                Ui.informar("Nome em uso", "Já existe uma edição chamada \"" + e.nome + "\". Escolha outro nome.");
                return;
            }
            estado.abrir(e, null);
        });
    }

    private void renomear() {
        Ui.perguntar("Renomear edição", "Novo nome", estado.edicao().nome).ifPresent(n -> {
            String nome = Edicao.nomeDeArquivo(n);
            if (nome.equals(estado.edicao().nome)) return;
            if (Files.exists(Edicao.arquivo(nome))) {
                Ui.informar("Nome em uso", "Já existe uma edição chamada \"" + nome + "\".");
                return;
            }
            estado.renomear(nome);
        });
    }

    private void excluirEdicao() {
        String nome = estado.edicao().nome;
        if (!Ui.confirmar("Excluir edição", "Apagar a edição \"" + nome + "\"? Os jogos já começados com ela continuam funcionando.")) return;
        try {
            if (estado.arquivo() != null) Files.deleteIfExists(estado.arquivo());
        } catch (java.io.IOException ex) {
            Ui.informar("Não deu para apagar", ex.getMessage());
            return;
        }
        List<Path> salvas = Edicao.salvas();
        if (salvas.isEmpty()) estado.abrir(EstadoEditor.nova(), null);
        else estado.abrir(Edicao.carregar(salvas.get(0)), salvas.get(0));
        App.atual().aviso("Edição excluída");
    }

    // ------------------------------------------------------------------ teclado
    @Override
    public boolean tecla(KeyEvent e) {
        if (e.isControlDown() && e.getCode() == KeyCode.Z) {
            boolean texto = raiz.getScene() != null && raiz.getScene().getFocusOwner() instanceof TextInputControl;
            if (texto) return false;
            desfazer();
            return true;
        }
        if (e.isControlDown() && e.getCode() == KeyCode.S) {
            salvar();
            return true;
        }
        if (e.getCode() == KeyCode.ESCAPE) {
            voltar();
            return true;
        }
        return false;
    }
}
