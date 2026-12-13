package br.futebas.ui.editor;

import br.futebas.dados.BancoMundo;
import br.futebas.dados.Db;
import br.futebas.editor.AplicadorEdicao;
import br.futebas.editor.Edicao;
import br.futebas.editor.EstadoEditor;
import br.futebas.mundo.Posicao;
import br.futebas.ui.comp.Imagens;
import br.futebas.ui.comp.Ui;
import br.futebas.ui.modelo.Textos;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Aba Clubes: lista com busca (por país) à esquerda; dados, escudo, divisão e elenco à direita. */
final class PainelClubes implements TelaEditor.Painel {
    private final TelaEditor tela;
    private final HBox raiz = new HBox();
    private final TextField busca = Campos.texto(null, "Buscar clube");
    private final Button filtroPais;
    private final CheckBox soMeus = new CheckBox("Só criados ou editados");
    private final ListView<String> lista = new ListView<>();
    private final Label contagem = Ui.rotulo("", "item-escolha-meta");
    private final StackPane formArea = new StackPane();
    private String selecionado;
    private String pais = "BRA";
    private boolean recarregando;

    PainelClubes(TelaEditor tela) {
        this.tela = tela;
        BancoMundo db = tela.estado().db();
        filtroPais = Campos.botaoPais(db, pais, p -> {
            pais = p;
            recarregar();
        });
        Button todos = Ui.botao("Todos", () -> {
            pais = null;
            filtroPais.setUserData(null);
            filtroPais.setGraphic(null);
            filtroPais.setText("Todos os países");
            recarregar();
        }, "fantasma");
        todos.setTooltip(new javafx.scene.control.Tooltip("Clubes de todos os países"));
        HBox.setHgrow(filtroPais, Priority.ALWAYS);
        busca.textProperty().addListener((o, a, b) -> recarregar());
        soMeus.selectedProperty().addListener((o, a, b) -> recarregar());
        lista.setCellFactory(x -> new ListCell<>() {
            @Override
            protected void updateItem(String id, boolean vazio) {
                super.updateItem(id, vazio);
                setText(null);
                setGraphic(vazio || id == null ? null : Campos.linhaClube(tela.estado(), id, 24));
            }
        });
        lista.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
            if (recarregando || b == null) return;
            selecionado = b;
            mostrarFormulario();
        });
        Button novo = Ui.botao("+ Novo clube", this::novoClube, "primario");
        novo.setMaxWidth(Double.MAX_VALUE);
        HBox titulo = Ui.linha(8, Ui.rotulo("Clubes", "coluna-titulo"), Ui.espaco(), contagem);
        VBox col = new VBox(8, titulo, busca, Ui.linha(6, filtroPais, todos), soMeus, lista, novo);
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

    void selecionar(String id) {
        Db.Clube c = tela.estado().db().clubes.get(id);
        if (c != null && pais != null && !pais.equals(c.pais())) {
            pais = c.pais();
            filtroPais.setUserData(pais);
            filtroPais.setText(null);
            filtroPais.setGraphic(Ui.linha(8, Imagens.bandeira(pais, 13), Ui.rotulo(Campos.pais(tela.estado().db(), pais))));
        }
        busca.setText("");
        selecionado = id;
    }

    private void recarregar() {
        EstadoEditor est = tela.estado();
        BancoMundo db = est.db();
        String q = Campos.norm(busca.getText());
        List<Db.Clube> l = new ArrayList<>();
        for (Db.Clube c : db.clubes.values()) {
            if (pais != null && !pais.equals(c.pais())) continue;
            if (soMeus.isSelected() && !est.clubeEditado(c.id())) continue;
            if (!q.isEmpty() && !Campos.norm(c.nome()).contains(q) && !Campos.norm(c.sigla()).equals(q)) continue;
            l.add(c);
        }
        // divisão (nível) primeiro, depois reputação: a Série A em cima, os sem divisão no fim
        l.sort(Comparator.comparingInt((Db.Clube c) -> {
            String d = est.divisaoNacional(c.id());
            return d == null ? 99 : AplicadorEdicao.nivel(db.competicoes.get(d));
        }).thenComparingDouble(c -> c.reputacao() == null ? 0 : -c.reputacao()).thenComparing(Db.Clube::nome));
        List<String> ids = new ArrayList<>(l.size());
        for (Db.Clube c : l) ids.add(c.id());
        recarregando = true;
        try {
            lista.getItems().setAll(ids);
            if (selecionado != null && ids.contains(selecionado)) {
                lista.getSelectionModel().select(selecionado);
                lista.scrollTo(Math.max(0, ids.indexOf(selecionado) - 3));
            } else lista.getSelectionModel().clearSelection();
        } finally {
            recarregando = false;
        }
        contagem.setText(Textos.milhar(ids.size()) + (ids.size() == 1 ? " clube" : " clubes"));
    }

    // ------------------------------------------------------------------ formulário
    private void mostrarFormulario() {
        EstadoEditor est = tela.estado();
        Db.Clube c = selecionado == null ? null : est.db().clubes.get(selecionado);
        if (c == null) {
            formArea.getChildren().setAll(vazio());
            return;
        }
        ScrollPane sp = Ui.rolar(formulario(est, c));
        sp.getStyleClass().add("ed-form-rolagem");
        formArea.getChildren().setAll(sp);
    }

    private Node vazio() {
        VBox v = Ui.vazio("Escolha um clube na lista para editar nome, cores, escudo, divisão e elenco, ou crie um clube novo.",
                "+ Novo clube", this::novoClube);
        v.setAlignment(Pos.CENTER);
        return v;
    }

    private Node formulario(EstadoEditor est, Db.Clube c) {
        BancoMundo db = est.db();
        Db.Clube orig = est.base.clubes.get(c.id());
        boolean novo = est.clubeNovo(c.id());
        String div = est.divisaoNacional(c.id());

        // ---------------- cabeçalho do clube
        Label nomeGrande = Ui.rotulo(c.nome(), "titulo-tela");
        String meta = Campos.pais(db, c.pais()) + (c.uf() != null ? " (" + c.uf() + ")" : "") + "  ·  " + Campos.nomeDivisao(db, div);
        HBox nomeLinha = Ui.linha(10, nomeGrande);
        Node marca = Campos.marca(novo, est.clubeEditado(c.id()));
        if (marca != null) nomeLinha.getChildren().add(marca);
        VBox id = new VBox(2, nomeLinha, Ui.rotulo(meta, "texto-medio"));
        HBox.setHgrow(id, Priority.ALWAYS);
        Button escudo = Ui.botao("Escolher escudo…", () -> escolherEscudo(c), "");
        VBox botoesEscudo = new VBox(6, escudo);
        Edicao.ClubeEd ed = est.edicao().clube(c.id());
        if (ed != null && ed.escudo != null) botoesEscudo.getChildren().add(Ui.botao(novo ? "Tirar escudo" : "Voltar ao escudo original", () ->
                est.mudar("tirar o escudo de " + c.nome(), e -> EstadoEditor.garantirClube(e, c.id()).escudo = null), "fantasma"));
        botoesEscudo.setAlignment(Pos.CENTER_RIGHT);
        HBox topo = Ui.linha(16, Campos.escudo(c, 76), id, botoesEscudo);
        topo.getStyleClass().add("ed-topo");

        // ---------------- dados
        TextField nome = Campos.texto(c.nome(), "Nome do clube");
        TextField sigla = Campos.texto(c.sigla(), "3 letras");
        Button paisB = Campos.botaoPais(db, c.pais(), null);
        ComboBox<String> uf = new ComboBox<>();
        uf.getItems().add("—");
        uf.getItems().addAll(Campos.ufs(db));
        uf.getSelectionModel().select(c.uf() == null ? "—" : c.uf());
        VBox campoUf = Campos.campo("Estado", uf);
        Runnable mostrarUf = () -> {
            boolean bra = "BRA".equals(Campos.paisDe(paisB));
            campoUf.setDisable(!bra);
        };
        paisB.setOnAction(null);
        paisB.setOnAction(e -> Campos.escolherPais(db, Campos.paisDe(paisB)).ifPresent(p -> {
            paisB.setUserData(p);
            paisB.setText(null);
            paisB.setGraphic(Ui.linha(8, Imagens.bandeira(p, 13), Ui.rotulo(Campos.pais(db, p))));
            mostrarUf.run();
        }));
        mostrarUf.run();
        TextField cidade = Campos.texto(c.cidade(), "Cidade");
        TextField estadio = Campos.texto(c.estadio(), "Estádio");
        Spinner<Integer> capacidade = Campos.numero(0, 250_000, c.capacidade() == null ? 0 : c.capacidade());
        TextField orcamento = Campos.texto(c.orcamentoRef() == null || c.orcamentoRef() == 0 ? "" : String.valueOf(Math.round(c.orcamentoRef() / 1e6)), "automático");
        Slider rep = new Slider(1, 100, c.reputacao() == null ? 40 : c.reputacao());
        Label repValor = Ui.rotulo("", "ed-valor");
        rep.valueProperty().addListener((o, a, b) -> repValor.setText(String.valueOf(Math.round(b.doubleValue()))));
        repValor.setText(String.valueOf(Math.round(rep.getValue())));
        repValor.setMinWidth(28);
        HBox.setHgrow(rep, Priority.ALWAYS);
        HBox repLinha = Ui.linha(8, rep, repValor);
        ColorPicker cor1 = new ColorPicker(Campos.cor(c.cor1(), "#1f6f43"));
        ColorPicker cor2 = new ColorPicker(Campos.cor(c.cor2(), "#ffffff"));
        for (ColorPicker cp : List.of(cor1, cor2)) cp.setMaxWidth(Double.MAX_VALUE);
        Label erro = Campos.erro();

        Node grade = Campos.grade(3,
                Campos.campo("Nome", nome), Campos.campo("Sigla", sigla), Campos.campo("País", paisB),
                campoUf, Campos.campo("Cidade", cidade), Campos.campo("Estádio", estadio),
                Campos.campo("Capacidade do estádio", capacidade), Campos.campo("Orçamento (R$ milhões por ano)", orcamento),
                Campos.campo("Tamanho do clube (reputação 1–100)", repLinha),
                Campos.campo("Cor principal", cor1), Campos.campo("Cor secundária", cor2));

        Button aplicar = Ui.botao("Aplicar alterações", () -> aplicar(c, orig, nome, sigla, paisB, uf, cidade, estadio, capacidade, orcamento, rep,
                cor1, cor2, erro), "primario");
        aplicar.setDefaultButton(true);
        HBox botoes = Ui.linha(8, aplicar);
        if (novo) botoes.getChildren().add(Ui.botao("Excluir clube", () -> excluir(c), "perigo"));
        else if (est.clubeEditado(c.id()))
            botoes.getChildren().add(Ui.botao("Desfazer edições deste clube", () -> est.reverterClube(c.id()), "fantasma"));
        VBox dados = Campos.secao("Dados do clube", null, grade, erro, botoes);

        // ---------------- divisão
        VBox divisoes = Campos.secao("Divisão em " + br.futebas.Balanceamento.ANO_INICIAL, null, linhasDivisao(est, c));

        // ---------------- elenco
        List<Integer> ids = new ArrayList<>(est.elenco(c.id()));
        ids.sort(Comparator.comparingInt((Integer j) -> Posicao.de(db.jogadores.get(j).posicao()).ordinal())
                .thenComparingInt(j -> -db.jogadores.get(j).forca()));
        double soma = 0;
        for (int j : ids) soma += db.jogadores.get(j).forca();
        String media = ids.isEmpty() ? "" : "  ·  força média " + Math.round(soma / ids.size());
        Button novoJog = Ui.botao("+ Novo jogador", () -> tela.jogadores().novoJogador(c.id()), "fantasma");
        VBox elenco = Campos.secao("Elenco (" + ids.size() + ")" + media, novoJog, linhasElenco(est, ids));
        if (ids.size() < AplicadorEdicao.ELENCO_MINIMO && est.divisaoNacional(c.id()) != null)
            elenco.getChildren().add(1, Ui.rotulo("Com menos de " + AplicadorEdicao.ELENCO_MINIMO + " jogadores, o jogo completa o elenco com jogadores gerados.", "texto-suave"));

        VBox v = new VBox(14, topo, dados, divisoes, elenco);
        v.getStyleClass().add("ed-form");
        return v;
    }

    private Node linhasDivisao(EstadoEditor est, Db.Clube c) {
        BancoMundo db = est.db();
        VBox v = new VBox(10);
        String chaveNac = AplicadorEdicao.piramide("nacional", c.pais(), null);
        String nac = est.divisaoNacional(c.id());
        Button bNac = Ui.botao(nac == null ? "Sem divisão" : Campos.nomeDivisao(db, nac) + "  ·  " + AplicadorEdicao.nivel(db.competicoes.get(nac)) + "ª divisão",
                () -> Campos.escolherDivisao(est, "Divisão nacional de " + c.nome(), chaveNac, nac, true)
                        .ifPresent(d -> est.moverClube(c.id(), chaveNac, d.isEmpty() ? null : d)), "ed-seletor");
        bNac.setMaxWidth(Double.MAX_VALUE);
        HBox linhaNac = Ui.linha(12, Ui.rotulo("Liga nacional", "ed-rotulo-linha"), bNac);
        HBox.setHgrow(bNac, Priority.ALWAYS);
        if (nac != null) linhaNac.getChildren().add(Ui.botao("Ver divisão", () -> tela.abrirDivisao(nac), "fantasma"));
        v.getChildren().add(linhaNac);
        if ("BRA".equals(c.pais()) && c.uf() != null) {
            String chaveEst = AplicadorEdicao.piramide("estadual", "BRA", c.uf());
            if (!est.divisoes(chaveEst).isEmpty()) {
                String es = est.divisaoNa(c.id(), chaveEst);
                Button bEst = Ui.botao(es == null ? "Sem estadual" : Campos.nomeDivisao(db, es),
                        () -> Campos.escolherDivisao(est, "Estadual de " + c.nome(), chaveEst, es, true)
                                .ifPresent(d -> est.moverClube(c.id(), chaveEst, d.isEmpty() ? null : d)), "ed-seletor");
                bEst.setMaxWidth(Double.MAX_VALUE);
                HBox.setHgrow(bEst, Priority.ALWAYS);
                v.getChildren().add(Ui.linha(12, Ui.rotulo("Estadual (" + c.uf() + ")", "ed-rotulo-linha"), bEst));
            }
        }
        v.getChildren().add(Ui.rotulo("Ao trocar, o clube sai da divisão antiga e o tamanho das duas é ajustado.", "texto-suave"));
        return v;
    }

    private Node linhasElenco(EstadoEditor est, List<Integer> ids) {
        BancoMundo db = est.db();
        VBox v = new VBox(0);
        v.getStyleClass().add("ed-elenco");
        if (ids.isEmpty()) {
            v.getChildren().add(Ui.rotulo("Nenhum jogador.", "texto-suave"));
            return v;
        }
        for (int id : ids) {
            Db.Jogador j = db.jogadores.get(id);
            Label nome = Ui.link(j.nomeExibicao(), () -> tela.abrirJogador(id));
            nome.setMinWidth(0);
            HBox.setHgrow(nome, Priority.ALWAYS);
            nome.setMaxWidth(Double.MAX_VALUE);
            Label idade = Ui.rotulo((AplicadorEdicao.ANO - j.anoNascimento()) + " anos", "texto-suave");
            idade.setMinWidth(62);
            Node band = Imagens.bandeira(j.pais(), 11);
            Button mover = Ui.botao("Mover…", () -> Campos.escolherClube(est, "Mover " + j.nomeExibicao() + " para", null, j.clubeId())
                    .ifPresent(cl -> est.moverJogador(id, cl)), "fantasma", "ed-mini");
            HBox h = Ui.linha(10, Ui.pos(Posicao.de(j.posicao())), band, nome, idade, Ui.forca(j.forca()));
            Node m = Campos.marca(est.jogadorNovo(id), est.jogadorEditado(id));
            if (m != null) h.getChildren().add(m);
            h.getChildren().add(mover);
            h.getStyleClass().add("ed-linha");
            v.getChildren().add(h);
        }
        return v;
    }

    // ------------------------------------------------------------------ ações
    private void aplicar(Db.Clube c, Db.Clube orig, TextField nome, TextField sigla, Button paisB, ComboBox<String> uf, TextField cidade,
                         TextField estadio, Spinner<Integer> capacidade, TextField orcamento, Slider rep, ColorPicker cor1, ColorPicker cor2, Label erro) {
        EstadoEditor est = tela.estado();
        String n = nome.getText().trim();
        if (n.isEmpty()) {
            Campos.mostrarErro(erro, "Dê um nome ao clube.");
            return;
        }
        String s = sigla.getText().trim().toUpperCase();
        if (s.length() > 4) {
            Campos.mostrarErro(erro, "A sigla tem no máximo 4 letras (ex.: FLA).");
            return;
        }
        Long orc = null;
        String to = orcamento.getText().trim().replace(",", ".");
        if (!to.isEmpty()) {
            try {
                double v = Double.parseDouble(to);
                if (v < 0 || v > 20_000) throw new NumberFormatException();
                orc = Math.round(v * 1e6);
            } catch (NumberFormatException ex) {
                Campos.mostrarErro(erro, "Orçamento: escreva só o número em milhões de reais (ex.: 120).");
                return;
            }
        }
        String p = Campos.paisDe(paisB);
        String u = "BRA".equals(p) && uf.getValue() != null && !"—".equals(uf.getValue()) ? uf.getValue() : null;
        boolean mudouPais = !Objects.equals(p, c.pais());
        if (mudouPais) {
            String div = est.divisaoNacional(c.id());
            if (div != null && !Ui.confirmar("Trocar o país do clube",
                    c.nome() + " sai da " + Campos.nomeDivisao(est.db(), div) + " e fica sem divisão em " + Campos.pais(est.db(), p) + ". Continuar?")) return;
        }
        Campos.mostrarErro(erro, null);
        Long orcF = orc;
        int capF = Campos.valor(capacidade);
        String c1 = Campos.hex(cor1.getValue()), c2 = Campos.hex(cor2.getValue());
        double r = Math.round(rep.getValue());
        List<String[]> sair = new ArrayList<>(); // {divisão, pirâmide}
        if (mudouPais) {
            String dn = est.divisaoNacional(c.id()), de = est.divisaoEstadual(c.id());
            if (dn != null) sair.add(new String[] {dn});
            if (de != null) sair.add(new String[] {de});
        }
        est.mudar("editar " + n, e -> {
            Edicao.ClubeEd x = EstadoEditor.garantirClube(e, c.id());
            x.nome = dif(n, orig == null ? null : orig.nome(), x.novo);
            x.sigla = dif(s.isEmpty() ? null : s, orig == null ? null : orig.sigla(), x.novo);
            x.pais = dif(p, orig == null ? null : orig.pais(), x.novo);
            x.uf = dif(u, orig == null ? null : orig.uf(), x.novo);
            x.cidade = dif(vazio(cidade.getText()), orig == null ? null : orig.cidade(), x.novo);
            x.estadio = dif(vazio(estadio.getText()), orig == null ? null : orig.estadio(), x.novo);
            x.capacidade = capF == 0 ? null : dif(capF, orig == null ? null : orig.capacidade(), x.novo);
            x.orcamento = dif(orcF, orig == null ? null : orig.orcamentoRef(), x.novo);
            x.reputacao = orig != null && orig.reputacao() != null && Math.round(orig.reputacao()) == r ? null : Double.valueOf(r);
            x.cor1 = dif(c1, orig == null ? null : orig.cor1(), x.novo);
            x.cor2 = dif(c2, orig == null ? null : orig.cor2(), x.novo);
            for (String[] d : sair) {
                Edicao.DivisaoEd de = EstadoEditor.garantirDivisao(e, d[0]);
                List<String> l = new ArrayList<>(est.clubesDe(d[0]));
                l.remove(c.id());
                de.clubes = l;
            }
        });
    }

    private static String vazio(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** Clube do banco: guarda só o que mudou (null = como no banco). Clube novo: guarda tudo. */
    private static <T> T dif(T valor, T doBanco, boolean novo) {
        if (novo) return valor;
        return Objects.equals(valor, doBanco) ? null : valor;
    }

    private void escolherEscudo(Db.Clube c) {
        FileChooser fc = new FileChooser();
        fc.setTitle("Escudo de " + c.nome());
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Imagens (PNG, JPG)", "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"));
        File f = fc.showOpenDialog(raiz.getScene() == null ? null : raiz.getScene().getWindow());
        if (f == null) return;
        try {
            javafx.scene.image.Image img = new javafx.scene.image.Image(f.toURI().toString());
            if (img.isError() || img.getWidth() < 8) {
                Ui.informar("Imagem inválida", "Não deu para abrir essa imagem. Use um arquivo PNG ou JPG.");
                return;
            }
            String rel = Campos.copiarEscudo(f.toPath(), c.id());
            tela.estado().mudar("trocar o escudo de " + c.nome(), e -> EstadoEditor.garantirClube(e, c.id()).escudo = rel);
        } catch (java.io.IOException ex) {
            Ui.informar("Não deu para usar a imagem", ex.getMessage());
        }
    }

    private void excluir(Db.Clube c) {
        EstadoEditor est = tela.estado();
        int criados = 0;
        for (Edicao.JogadorEd j : est.edicao().jogadores) if (j.novo && c.id().equals(j.clube)) criados++;
        if (!Ui.confirmar("Excluir clube", "Excluir " + c.nome() + "? Os " + criados + " jogadores criados com ele também saem (dá para desfazer).")) return;
        est.excluirClube(c.id());
        selecionado = null;
    }

    // ------------------------------------------------------------------ novo clube
    void novoClube() {
        novoClube(null);
    }

    /** Diálogo do clube novo (nome, país, estado, divisão e força do elenco gerado). {@code divisao}: já escolhida. */
    void novoClube(String divisaoFixa) {
        EstadoEditor est = tela.estado();
        BancoMundo db = est.db();
        Db.Competicao fixa = divisaoFixa == null ? null : db.competicoes.get(divisaoFixa);
        String paisIni = fixa != null && fixa.pais() != null ? fixa.pais() : pais != null ? pais : "BRA";
        TextField nome = Campos.texto(null, "Ex.: Atlético da Serra");
        Button paisB = Campos.botaoPais(db, paisIni, null);
        ComboBox<String> uf = new ComboBox<>();
        uf.getItems().add("—");
        uf.getItems().addAll(Campos.ufs(db));
        uf.getSelectionModel().select(fixa != null && fixa.uf() != null ? fixa.uf() : "—");
        ComboBox<String> div = new ComboBox<>();
        div.setMaxWidth(Double.MAX_VALUE);
        Spinner<Integer> forca = Campos.numero(35, 90, 62);
        Label dicaForca = Ui.rotulo("", "texto-suave");
        VBox campoUf = Campos.campo("Estado", uf);
        Runnable porPais = () -> {
            String p = Campos.paisDe(paisB);
            campoUf.setDisable(!"BRA".equals(p));
            div.getItems().clear();
            div.getItems().add("");
            if (fixa != null) {
                div.getItems().setAll(fixa.id());
            } else {
                for (Db.Competicao c : est.divisoes(AplicadorEdicao.piramide("nacional", p, null))) div.getItems().add(c.id());
            }
            div.getSelectionModel().select(fixa != null ? fixa.id() : div.getItems().size() > 1 ? div.getItems().get(div.getItems().size() - 1) : "");
        };
        div.setCellFactory(x -> celulaDivisao(db));
        div.setButtonCell(celulaDivisao(db));
        div.valueProperty().addListener((o, a, b) -> {
            int f = forcaMediaDivisao(est, b);
            if (f > 0) {
                forca.getValueFactory().setValue(f);
                dicaForca.setText("Média da divisão: " + f);
            } else dicaForca.setText("");
        });
        paisB.setOnAction(e -> Campos.escolherPais(db, Campos.paisDe(paisB)).ifPresent(p -> {
            paisB.setUserData(p);
            paisB.setText(null);
            paisB.setGraphic(Ui.linha(8, Imagens.bandeira(p, 13), Ui.rotulo(Campos.pais(db, p))));
            porPais.run();
        }));
        porPais.run();
        if (fixa != null) paisB.setDisable(true);
        Label erro = Campos.erro();
        VBox v = new VBox(12, Campos.grade(2, Campos.campo("Nome", nome), Campos.campo("País", paisB), campoUf,
                Campos.campo("Divisão em " + br.futebas.Balanceamento.ANO_INICIAL, div), Campos.campo("Força do elenco gerado", forca), dicaForca),
                Ui.rotulo("O clube começa com " + AplicadorEdicao.ELENCO_NOVO + " jogadores gerados (dá para editar cada um depois).", "texto-suave"), erro);
        v.setPrefWidth(520);
        while (true) {
            int r = Campos.modal("Novo clube", v, x -> javafx.application.Platform.runLater(nome::requestFocus), "Criar clube", "Cancelar");
            if (r != 0) return;
            String n = nome.getText().trim();
            if (n.isEmpty()) {
                Campos.mostrarErro(erro, "Dê um nome ao clube.");
                continue;
            }
            String p = Campos.paisDe(paisB);
            String d = div.getValue() == null || div.getValue().isEmpty() ? null : div.getValue();
            String u = "BRA".equals(p) && uf.getValue() != null && !"—".equals(uf.getValue()) ? uf.getValue() : null;
            String id = est.criarClube(n, p, u, d, Campos.valor(forca));
            if (u != null) {
                // estadual: entra na última divisão do estado, se houver
                List<Db.Competicao> ests = est.divisoes(AplicadorEdicao.piramide("estadual", "BRA", u));
                if (!ests.isEmpty()) est.moverClube(id, AplicadorEdicao.piramide("estadual", "BRA", u), ests.get(ests.size() - 1).id());
            }
            pais = p;
            filtroPais.setUserData(p);
            filtroPais.setText(null);
            filtroPais.setGraphic(Ui.linha(8, Imagens.bandeira(p, 13), Ui.rotulo(Campos.pais(est.db(), p))));
            tela.abrirClube(id);
            return;
        }
    }

    private static ListCell<String> celulaDivisao(BancoMundo db) {
        return new ListCell<>() {
            @Override
            protected void updateItem(String id, boolean vazio) {
                super.updateItem(id, vazio);
                setGraphic(null);
                setText(vazio || id == null ? null : id.isEmpty() ? "Sem divisão" : Campos.nomeDivisao(db, id));
            }
        };
    }

    /** Força média dos elencos de uma divisão (0 se não der). */
    static int forcaMediaDivisao(EstadoEditor est, String divId) {
        if (divId == null || divId.isEmpty()) return 0;
        double s = 0;
        int n = 0;
        for (String cl : est.clubesDe(divId)) {
            List<Integer> el = est.elenco(cl);
            if (el.size() < 11) continue;
            List<Integer> f = new ArrayList<>();
            for (int j : el) f.add(est.db().jogadores.get(j).forca());
            f.sort(Comparator.reverseOrder());
            double t = 0;
            for (int i = 0; i < 18 && i < f.size(); i++) t += f.get(i);
            s += t / Math.min(18, f.size());
            n++;
        }
        return n == 0 ? 0 : (int) Math.round(s / n);
    }
}
