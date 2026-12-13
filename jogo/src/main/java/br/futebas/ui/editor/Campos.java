package br.futebas.ui.editor;

import br.futebas.dados.BancoMundo;
import br.futebas.dados.Db;
import br.futebas.editor.AplicadorEdicao;
import br.futebas.editor.EstadoEditor;
import br.futebas.ui.comp.Escudo;
import br.futebas.ui.comp.Imagens;
import br.futebas.ui.comp.Ui;
import br.futebas.ui.modelo.Textos;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;

/** Peças do Editor: campos com rótulo, seções, escudo da visão, etiquetas e os seletores com busca. */
final class Campos {
    private Campos() {}

    // ------------------------------------------------------------------ formulário
    static VBox campo(String rotulo, Node controle) {
        VBox v = new VBox(4, Ui.rotulo(rotulo, "ed-rotulo"), controle);
        v.setMinWidth(0);
        if (controle instanceof Region r) r.setMaxWidth(Double.MAX_VALUE);
        return v;
    }

    /** Grade de campos em {@code colunas} colunas iguais. */
    static GridPane grade(int colunas, Node... campos) {
        GridPane g = new GridPane();
        g.setHgap(14);
        g.setVgap(12);
        for (int i = 0; i < colunas; i++) {
            ColumnConstraints c = new ColumnConstraints();
            c.setPercentWidth(100.0 / colunas);
            c.setHgrow(Priority.ALWAYS);
            g.getColumnConstraints().add(c);
        }
        for (int i = 0; i < campos.length; i++) if (campos[i] != null) g.add(campos[i], i % colunas, i / colunas);
        return g;
    }

    static VBox secao(String titulo, Node acoes, Node... filhos) {
        VBox v = Ui.painelAcoes(titulo, acoes, filhos);
        v.getStyleClass().add("ed-secao");
        return v;
    }

    static TextField texto(String valor, String dica) {
        TextField t = new TextField(valor == null ? "" : valor);
        t.setPromptText(dica);
        return t;
    }

    static Spinner<Integer> numero(int min, int max, int valor) {
        Spinner<Integer> s = new Spinner<>(new SpinnerValueFactory.IntegerSpinnerValueFactory(min, max, Math.max(min, Math.min(max, valor))));
        s.setEditable(true);
        s.setMaxWidth(Double.MAX_VALUE);
        // texto digitado vale ao sair do campo (sem isso o valor só muda pelas setas)
        s.focusedProperty().addListener((o, a, b) -> {
            if (!b) confirmar(s);
        });
        return s;
    }

    /** Valor do spinner considerando o que foi digitado e ainda não confirmado. */
    static int valor(Spinner<Integer> s) {
        confirmar(s);
        return s.getValue();
    }

    private static void confirmar(Spinner<Integer> s) {
        try {
            int v = Integer.parseInt(s.getEditor().getText().trim());
            var f = (SpinnerValueFactory.IntegerSpinnerValueFactory) s.getValueFactory();
            f.setValue(Math.max(f.getMin(), Math.min(f.getMax(), v)));
        } catch (NumberFormatException e) {
            s.getEditor().setText(String.valueOf(s.getValue()));
        }
    }

    static Label tag(String texto, String cor) {
        Label l = Ui.etiqueta(texto, cor);
        l.getStyleClass().add("ed-tag");
        return l;
    }

    /** Etiqueta NOVO / EDITADO (ou nada). */
    static Node marca(boolean novo, boolean editado) {
        if (novo) return tag("NOVO", "verde");
        if (editado) return tag("EDITADO", "ambar");
        return null;
    }

    static Label erro() {
        Label l = Ui.rotulo("", "ed-erro");
        l.setWrapText(true);
        l.setVisible(false);
        l.setManaged(false);
        return l;
    }

    static void mostrarErro(Label l, String texto) {
        l.setText(texto == null ? "" : texto);
        boolean v = texto != null && !texto.isBlank();
        l.setVisible(v);
        l.setManaged(v);
    }

    // ------------------------------------------------------------------ escudo e cores
    /** Escudo do clube na visão do Editor: a imagem escolhida (ou a do jogo) ou o brasão desenhado com as cores. */
    static Node escudo(Db.Clube c, double h) {
        StackPane p = new StackPane();
        p.setMinSize(h, h);
        p.setPrefSize(h, h);
        p.setMaxSize(h, h);
        if (c == null) return p;
        String rel = c.escudoPng() != null ? c.escudoPng() : "assets/escudos/" + c.id() + ".png";
        if (Imagens.arquivo(rel) != null) {
            var img = Imagens.imagemCaixa(rel, h, h);
            if (img != null) {
                ImageView v = new ImageView(img);
                v.setFitWidth(h);
                v.setFitHeight(h);
                v.setPreserveRatio(true);
                v.setSmooth(true);
                p.getChildren().add(v);
                return p;
            }
        }
        p.getChildren().add(Escudo.desenhar(c.id(), c.nome(), c.cor1(), c.cor2(), h));
        return p;
    }

    static String hex(Color c) {
        return String.format(Locale.ROOT, "#%02x%02x%02x", (int) Math.round(c.getRed() * 255), (int) Math.round(c.getGreen() * 255),
                (int) Math.round(c.getBlue() * 255));
    }

    static Color cor(String hex, String padrao) {
        try {
            return Color.web(hex != null ? hex : padrao);
        } catch (RuntimeException e) {
            return Color.web(padrao);
        }
    }

    /** Copia a imagem escolhida para a pasta do editor (nome novo a cada troca) e devolve o caminho relativo. */
    static String copiarEscudo(Path origem, String clubeId) throws java.io.IOException {
        String n = origem.getFileName().toString().toLowerCase(Locale.ROOT);
        String ext = n.endsWith(".jpg") || n.endsWith(".jpeg") ? ".jpg" : n.endsWith(".gif") ? ".gif" : n.endsWith(".bmp") ? ".bmp" : ".png";
        Path pasta = br.futebas.editor.Edicao.pasta().resolve("escudos");
        Files.createDirectories(pasta);
        String nome = clubeId + "-" + Long.toString(System.currentTimeMillis(), 36) + ext;
        Files.copy(origem, pasta.resolve(nome), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return "escudos/" + nome;
    }

    // ------------------------------------------------------------------ textos
    static String norm(String s) {
        if (s == null) return "";
        return java.text.Normalizer.normalize(s.trim().toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    static String pais(BancoMundo db, String id) {
        Db.Pais p = id == null ? null : db.pais(id);
        return p != null && p.nome() != null ? p.nome() : id == null ? "—" : id;
    }

    /** Países com o Brasil primeiro, depois em ordem alfabética. */
    static List<String> paises(BancoMundo db) {
        List<String> l = new ArrayList<>(db.paises.keySet());
        l.sort(Comparator.comparingInt((String p) -> "BRA".equals(p) ? 0 : 1).thenComparing(p -> norm(pais(db, p))));
        return l;
    }

    /** Estados (UF) dos clubes brasileiros. */
    static List<String> ufs(BancoMundo db) {
        TreeSet<String> s = new TreeSet<>();
        for (Db.Clube c : db.clubes.values()) if ("BRA".equals(c.pais()) && c.uf() != null && c.uf().length() == 2) s.add(c.uf());
        return new ArrayList<>(s);
    }

    static String nomeDivisao(BancoMundo db, String id) {
        if (id == null) return "Sem divisão";
        Db.Competicao c = db.competicoes.get(id);
        return c == null ? id : Textos.curto(c.nome());
    }

    // ------------------------------------------------------------------ diálogo dentro da janela
    /**
     * Diálogo na janela (como {@link Ui#modal}), com um jeito de fechar por dentro: {@code aoMontar}
     * recebe a função que escolhe um botão (duplo clique numa lista, Enter na busca...).
     */
    static int modal(String titulo, Node conteudo, Consumer<IntConsumer> aoMontar, String... botoes) {
        if (Ui.camadaModal == null || Ui.semDialogos) return botoes.length - 1;
        int[] escolha = {botoes.length - 1};
        Object chave = new Object();
        StackPane fundo = new StackPane();
        boolean[] fechado = {false};
        Runnable fechar = () -> {
            if (fechado[0]) return;
            fechado[0] = true;
            Ui.camadaModal.getChildren().remove(fundo);
            Ui.camadaModal.setVisible(!Ui.camadaModal.getChildren().isEmpty());
            Platform.exitNestedEventLoop(chave, null);
        };
        IntConsumer escolher = k -> {
            escolha[0] = k;
            fechar.run();
        };
        VBox caixa = Ui.caixaModal(titulo, conteudo, "ed-modal", null, escolher, botoes);
        fundo.getChildren().add(caixa);
        fundo.getStyleClass().add("sobreposicao");
        fundo.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                escolher.accept(botoes.length - 1);
                e.consume();
            }
        });
        if (aoMontar != null) aoMontar.accept(escolher);
        Ui.camadaModal.getChildren().add(fundo);
        Ui.camadaModal.setVisible(true);
        Platform.runLater(caixa::requestFocus);
        Platform.enterNestedEventLoop(chave);
        return escolha[0];
    }

    /**
     * Seletor com busca: lista filtrada pelo texto (sem acento), duplo clique ou Enter escolhem.
     * {@code celula} desenha cada item; {@code texto} é o que a busca procura.
     */
    static <T> Optional<T> escolher(String titulo, String dica, List<T> itens, T atual, Function<T, String> texto, Function<T, Node> celula) {
        TextField busca = texto(null, dica);
        ListView<T> lista = new ListView<>();
        lista.getStyleClass().add("ed-lista-escolha");
        lista.setPrefSize(440, 380);
        lista.setCellFactory(x -> new ListCell<>() {
            @Override
            protected void updateItem(T t, boolean vazio) {
                super.updateItem(t, vazio);
                setText(null);
                setGraphic(vazio || t == null ? null : celula.apply(t));
            }
        });
        List<String> normas = new ArrayList<>(itens.size());
        for (T t : itens) normas.add(norm(texto.apply(t)));
        Runnable filtrar = () -> {
            String q = norm(busca.getText());
            List<T> l = new ArrayList<>();
            for (int i = 0; i < itens.size() && l.size() < 500; i++) if (q.isEmpty() || normas.get(i).contains(q)) l.add(itens.get(i));
            lista.getItems().setAll(l);
            if (!l.isEmpty()) lista.getSelectionModel().select(atual != null && l.contains(atual) && q.isEmpty() ? atual : l.get(0));
        };
        busca.textProperty().addListener((o, a, b) -> filtrar.run());
        filtrar.run();
        if (atual != null) lista.scrollTo(atual);
        busca.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.DOWN) {
                lista.requestFocus();
                e.consume();
            }
        });
        VBox v = new VBox(8, busca, lista);
        int r = modal(titulo, v, escolher -> {
            lista.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && lista.getSelectionModel().getSelectedItem() != null) escolher.accept(0);
            });
            Platform.runLater(busca::requestFocus);
        }, "Escolher", "Cancelar");
        return r == 0 ? Optional.ofNullable(lista.getSelectionModel().getSelectedItem()) : Optional.empty();
    }

    static Optional<String> escolherPais(BancoMundo db, String atual) {
        return escolher("Escolha o país", "Buscar país", paises(db), atual, p -> pais(db, p),
                p -> Ui.linha(10, Imagens.bandeira(p, 15), Ui.rotulo(pais(db, p))));
    }

    /** Clube da visão (dos maiores para os menores), com divisão na linha; {@code pais} null = todos. */
    static Optional<String> escolherClube(EstadoEditor est, String titulo, String pais, String atual) {
        List<String> ids = new ArrayList<>();
        for (Db.Clube c : est.clubesDoPais(pais)) ids.add(c.id());
        BancoMundo db = est.db();
        return escolher(titulo, "Buscar clube", ids, atual, id -> db.clubes.get(id).nome(), id -> linhaClube(est, id, 22));
    }

    /** Linha de clube: escudo, nome e divisão (com o país, se for de fora). */
    static HBox linhaClube(EstadoEditor est, String id, double tam) {
        Db.Clube c = est.db().clubes.get(id);
        Label n = Ui.rotulo(c == null ? id : c.nome());
        n.setMinWidth(0);
        String meta = c == null ? "" : pais(est.db(), c.pais()) + "  ·  " + nomeDivisao(est.db(), est.divisaoNacional(id));
        VBox t = new VBox(0, n, Ui.rotulo(meta, "item-escolha-meta"));
        t.setMinWidth(0);
        HBox.setHgrow(t, Priority.ALWAYS);
        HBox h = Ui.linha(10, escudo(c, tam), t);
        Node m = marca(est.clubeNovo(id), est.clubeEditado(id));
        if (m != null) h.getChildren().add(m);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    /** Divisão de uma pirâmide (ou "Sem divisão", se {@code semDivisao}). Devolve "" para sem divisão. */
    static Optional<String> escolherDivisao(EstadoEditor est, String titulo, String piramide, String atual, boolean semDivisao) {
        List<String> ids = new ArrayList<>();
        if (semDivisao) ids.add("");
        for (Db.Competicao c : est.divisoes(piramide)) ids.add(c.id());
        BancoMundo db = est.db();
        return escolher(titulo, "Buscar divisão", ids, atual == null ? "" : atual, id -> id.isEmpty() ? "Sem divisão" : nomeDivisao(db, id),
                id -> {
                    if (id.isEmpty()) return Ui.rotulo("Sem divisão", "texto-suave");
                    Db.Competicao c = db.competicoes.get(id);
                    return Ui.linha(10, Ui.rotulo(AplicadorEdicao.nivel(c) + "ª", "ed-nivel"), Ui.rotulo(Textos.curto(c.nome())),
                            Ui.espaco(), Ui.rotulo(est.clubesDe(id).size() + " clubes", "item-escolha-meta"));
                });
    }

    /** Botão que mostra a bandeira e o nome do país e abre o seletor. */
    static Button botaoPais(BancoMundo db, String pais, Consumer<String> aoEscolher) {
        Button b = new Button();
        b.getStyleClass().add("ed-seletor");
        b.setMaxWidth(Double.MAX_VALUE);
        b.setAlignment(Pos.CENTER_LEFT);
        Runnable mostrar = () -> {
            String p = (String) b.getUserData();
            b.setGraphic(p == null ? null : Ui.linha(8, Imagens.bandeira(p, 13), Ui.rotulo(pais(db, p))));
            b.setText(p == null ? "Escolher país" : null);
        };
        b.setUserData(pais);
        mostrar.run();
        b.setOnAction(e -> escolherPais(db, (String) b.getUserData()).ifPresent(p -> {
            b.setUserData(p);
            mostrar.run();
            if (aoEscolher != null) aoEscolher.accept(p);
        }));
        return b;
    }

    static String paisDe(Button b) {
        return (String) b.getUserData();
    }
}
