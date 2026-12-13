package br.futebas.ui.telas;

import br.futebas.Jogo;
import br.futebas.mundo.Clube;
import br.futebas.mundo.Jogador;
import br.futebas.ui.comp.Ui;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

/** Treino: duas opções por jogador (como no Brasfoot), ou deixar o auxiliar decidir. */
final class PainelTreino implements Hub.Painel {
    private static final String[] OPCOES = {"Auxiliar decide", "Principais", "Secundárias"};
    private final Hub hub;

    PainelTreino(Hub hub) {
        this.hub = hub;
    }

    @Override
    public Node construir() {
        Jogo j = hub.jogo();
        Clube c = hub.clube();
        if (c == null && j.meuTimeKings() != null) return kings(j, j.meuTimeKings());
        if (c == null) return Ui.conteudo(Ui.titulo("Treino"), Ui.vazio("Sem clube.", null, null));
        List<Jogador> todos = new ArrayList<>(j.elenco(c.id));
        todos.removeIf(Jogador::amador);
        TableView<Jogador> t = Ui.tabela();
        Ui.colPos(t, x -> x.posicao);
        Ui.col(t, "Jogador", 180, Jogador::nomeExibicao).setMinWidth(140);
        var colIdade = Ui.colNum(t, "Idade", 54, x -> x.idade(j.ano()));
        Ui.colForca(t, "Força", Jogador::forcaExibida);
        Ui.colNum(t, "POT", 54, x -> x.idade(j.ano()) <= 23 ? j.cpe(x.id) : null);
        var colMoral = Ui.colNum(t, "Moral", 56, x -> x.moral);
        double tetoClube = br.futebas.mundo.Evolucao.tetoClube(c);
        // o momento de cada um na curva de evolução (a mesma conta do motor: idade, potencial e teto do clube)
        Ui.colNo(t, "Fase", 118, x -> fase(j, x, tetoClube));
        TableColumn<Jogador, Jogador> treino = new TableColumn<>("Foco do treino");
        treino.setCellValueFactory(d -> new javafx.beans.property.ReadOnlyObjectWrapper<>(d.getValue()));
        treino.setCellFactory(x -> new TableCell<>() {
            private final ChoiceBox<String> cb = new ChoiceBox<>(FXCollections.observableArrayList(OPCOES));

            @Override
            protected void updateItem(Jogador jog, boolean vazio) {
                super.updateItem(jog, vazio);
                if (vazio || jog == null) {
                    setGraphic(null);
                    return;
                }
                cb.setOnAction(null);
                cb.getSelectionModel().select(jog.treino == null ? 0 : "principais".equals(jog.treino) ? 1 : 2);
                cb.setOnAction(e -> {
                    int i = cb.getSelectionModel().getSelectedIndex();
                    j.definirTreino(jog.id, i == 0 ? null : i == 1 ? "principais" : "secundarias");
                });
                cb.setStyle("-fx-font-size: 11.5px; -fx-padding: -2 0 -2 0;");
                setGraphic(cb);
            }
        });
        treino.setPrefWidth(170);
        t.getColumns().add(treino);
        Ui.somemQuandoEstreita(t, colMoral, colIdade);
        t.getItems().setAll(todos);

        VBox explica = Ui.painelAcoes("Treino", Ui.info("Principais: atributos da posição, a força sobe mais rápido. Secundárias: os outros atributos, mais versátil."),
                Ui.rotulo("Todo o elenco", "titulo-menor"),
                todoElenco(j, todos));
        explica.setPrefWidth(372);
        explica.setMinWidth(352);
        explica.setMaxHeight(VBox.USE_PREF_SIZE);
        // como a evolução acontece (o que antes só estava no código)
        int evoluindo = 0, auge = 0, declinio = 0, teto = 0;
        for (Jogador x : todos) switch (faseChave(j, x, tetoClube)) {
            case "evolucao" -> evoluindo++;
            case "teto" -> teto++;
            case "declinio" -> declinio++;
            default -> auge++;
        }
        VBox como = Ui.painel("Como o elenco evolui",
                Ui.linha(22, Ui.dado("Em evolução", String.valueOf(evoluindo)), Ui.dado("No auge", String.valueOf(auge)),
                        Ui.dado("Em declínio", String.valueOf(declinio)), Ui.dado("No teto", String.valueOf(teto))),
                Ui.separadorH(),
                Ui.linha(8, Ui.rotulo("Teto do clube", "texto-medio"), Ui.espaco(), Ui.forca((int) Math.round(tetoClube))),
                texto("A força muda duas vezes por temporada, no meio e no fim do ano. Contam a idade, o potencial (POT), "
                        + "os minutos jogados, a estrutura do clube e o foco do treino."),
                texto("Até 26 anos o jogador sobe rumo ao potencial; de 27 a 31 fica estável; a partir dos "
                        + br.futebas.Balanceamento.IDADE_DECLINIO + " começa a cair, e Secundárias segura um pouco a queda."),
                texto("Quem passa do teto do clube quase não cresce mais: precisa de um clube maior. Jovem de 18 a 23 que não joga perde potencial."));
        como.setPrefWidth(372);
        como.setMinWidth(352);
        como.setMaxHeight(VBox.USE_PREF_SIZE);
        VBox lado = new VBox(16, explica, como);
        lado.setMinWidth(352);
        VBox tab = Ui.painelTabela(null, null, t);
        HBox h = new HBox(16, tab, lado);
        HBox.setHgrow(tab, Priority.ALWAYS);
        VBox v = Ui.conteudo(Ui.titulo("Treino"), h);
        VBox.setVgrow(h, Priority.ALWAYS);
        return v;
    }

    private static javafx.scene.control.Label texto(String s) {
        javafx.scene.control.Label l = Ui.rotulo(s, "texto-suave");
        l.setWrapText(true);
        l.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        return l;
    }

    /** "evolucao", "auge", "declinio" ou "teto" (acima do teto do clube, ainda jovem). */
    static String faseChave(Jogo j, Jogador x, double tetoClube) {
        int idade = x.idade(j.ano());
        if (idade >= br.futebas.Balanceamento.IDADE_DECLINIO) return "declinio";
        if (idade < 27) {
            double tetoJ = br.futebas.mundo.Evolucao.tetoJogador(x, tetoClube);
            if (x.forca >= tetoJ - 0.5 && x.potencial > x.forca + 1) return "teto";
            return x.potencial > x.forca + 1 ? "evolucao" : "auge";
        }
        return "auge";
    }

    private static Node fase(Jogo j, Jogador x, double tetoClube) {
        return switch (faseChave(j, x, tetoClube)) {
            case "evolucao" -> Ui.etiqueta("em evolução", "verde");
            case "teto" -> Ui.etiqueta("no teto do clube", "ambar");
            case "declinio" -> Ui.etiqueta("em declínio", "vermelha");
            default -> Ui.etiqueta("no auge", "escura");
        };
    }

    /**
     * A mesma tela para o time da Kings (regra do dono: "Kings = futebol com 7", as mesmas telas): foco
     * por atleta ou do elenco inteiro. Na Kings, o treino mexe na força da escala da Kings (teto 80):
     * Principais sobe mais rápido; Secundárias sobe menos e segura a queda dos veteranos; o auxiliar
     * escolhe pela idade. Os presidentes que jogam não mudam. Os times da IA treinam sozinhos.
     */
    private Node kings(Jogo j, br.futebas.kings.LigaKings.TimeKings tk) {
        List<br.futebas.kings.LigaKings.AtletaKings> todos = new ArrayList<>(tk.elenco);
        TableView<br.futebas.kings.LigaKings.AtletaKings> t = Ui.tabela();
        Ui.colPos(t, x -> x.posicao);
        Ui.col(t, "Jogador", 200, x -> x.nome + (x.presidente ? " (presidente)" : ""));
        Ui.colNum(t, "Idade", 54, j::idadeKings);
        Ui.colForca(t, "Força", x -> (int) Math.round(x.forca));
        Ui.col(t, "Por semana", 90, x -> x.presidente ? "fixa" : String.format(java.util.Locale.ROOT, "%+.2f", j.evolucaoSemanalKings(x)).replace('.', ','));
        TableColumn<br.futebas.kings.LigaKings.AtletaKings, br.futebas.kings.LigaKings.AtletaKings> treino = new TableColumn<>("Foco do treino");
        treino.setCellValueFactory(d -> new javafx.beans.property.ReadOnlyObjectWrapper<>(d.getValue()));
        treino.setCellFactory(x -> new TableCell<>() {
            private final ChoiceBox<String> cb = new ChoiceBox<>(FXCollections.observableArrayList(OPCOES));

            @Override
            protected void updateItem(br.futebas.kings.LigaKings.AtletaKings a, boolean vazio) {
                super.updateItem(a, vazio);
                if (vazio || a == null) {
                    setGraphic(null);
                    return;
                }
                if (a.presidente) {
                    setGraphic(Ui.rotulo("Presidente: força fixa", "texto-suave"));
                    return;
                }
                cb.setOnAction(null);
                cb.getSelectionModel().select(a.treino == null ? 0 : "principais".equals(a.treino) ? 1 : 2);
                cb.setOnAction(e -> {
                    int i = cb.getSelectionModel().getSelectedIndex();
                    j.definirTreinoKings(a.chave(), i == 0 ? null : i == 1 ? "principais" : "secundarias");
                    getTableView().refresh();
                });
                cb.setStyle("-fx-font-size: 11.5px; -fx-padding: -2 0 -2 0;");
                setGraphic(cb);
            }
        });
        treino.setPrefWidth(170);
        t.getColumns().add(treino);
        t.getItems().setAll(todos);

        java.util.Set<String> usados = new java.util.HashSet<>();
        for (var x : todos) if (!x.presidente) usados.add(x.treino == null ? "" : x.treino);
        String comum = usados.size() == 1 ? usados.iterator().next() : null;
        String atual = comum == null ? null : comum.isEmpty() ? "Auxiliar decide" : "principais".equals(comum) ? "Principais" : "Secundárias";
        Node segmentos = Ui.segmentosCheios(List.of("Principais", "Secundárias", "Auxiliar decide"), x -> x, atual, x -> {
            j.definirTreinoKingsElenco("Principais".equals(x) ? "principais" : "Secundárias".equals(x) ? "secundarias" : null);
            hub.atualizar();
        });
        VBox explica = Ui.painelAcoes("Treino", Ui.info("Kings League: o treino muda a força toda semana, na escala da Kings (teto "
                        + Math.round(br.futebas.kings.Kings.FORCA_MAX) + "). Principais: sobe mais rápido. Secundárias: sobe menos e segura a queda dos veteranos. "
                        + "Auxiliar decide: principais até 29 anos, secundárias depois. Os presidentes que jogam têm força fixa."),
                Ui.rotulo("Todo o elenco", "titulo-menor"), segmentos);
        explica.setPrefWidth(372);
        explica.setMinWidth(352);
        explica.setMaxHeight(VBox.USE_PREF_SIZE);
        VBox tab = Ui.painelTabela(null, null, t);
        HBox h = new HBox(16, tab, explica);
        HBox.setHgrow(tab, Priority.ALWAYS);
        VBox v = Ui.conteudo(Ui.titulo("Treino"), h);
        VBox.setVgrow(h, Priority.ALWAYS);
        return v;
    }

    /**
     * "Todo o elenco": controle segmentado na largura do cartão (antes três botões soltos que
     * vazavam pela direita). Marcado quando o elenco inteiro está no mesmo treino.
     */
    private Node todoElenco(Jogo j, List<Jogador> todos) {
        java.util.Set<String> usados = new java.util.HashSet<>();
        for (Jogador x : todos) usados.add(x.treino == null ? "" : x.treino);
        String comum = usados.size() == 1 ? usados.iterator().next() : null;
        String atual = comum == null ? null : comum.isEmpty() ? "Auxiliar decide" : "principais".equals(comum) ? "Principais" : "Secundárias";
        return Ui.segmentosCheios(List.of("Principais", "Secundárias", "Auxiliar decide"), x -> x, atual, x -> {
            j.definirTreinoDoElenco("Principais".equals(x) ? "principais" : "Secundárias".equals(x) ? "secundarias" : null);
            hub.atualizar();
        });
    }
}
