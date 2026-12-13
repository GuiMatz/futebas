package br.futebas.ui.telas;

import br.futebas.ui.comp.CartaKings;
import br.futebas.ui.comp.Ui;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Coluna lateral da Kings no jogo ao vivo, só com as armas do jogo (pedido do dono, 12/11/2026:
 * a sua carta e o pênalti do presidente viraram botões pequenos ao lado de "Tática e trocas",
 * {@link br.futebas.ui.comp.BotoesKings}):
 * <ul>
 *   <li>"Suas armas": um cartão com o estado da sua carta e outro do pênalti do presidente;</li>
 *   <li>"Arma do adversário": a carta dele virada ("?") até ele usar, depois aberta com o resultado.</li>
 * </ul>
 * A fase do jogo, a linha do tempo dos 40 minutos e os efeitos em curso (gol duplo, estrela,
 * suspensão) ficam no placar (11/12/2026: "parece uma bagunça" — uma informação num lugar só).
 */
final class PainelKingsLateral extends VBox {
    private final StackPane lugarRival = new StackPane();
    private CartaKings rival;
    private final VBox armas = new VBox(8);
    private final Label nomeRival = Ui.rotulo("", "texto-pequeno"), resultadoRival = Ui.rotulo("Ainda não usou.", "texto-pequeno");

    PainelKingsLateral() {
        super(12);
        getStyleClass().addAll("coluna-partida", "kings-lateral");
        setPrefWidth(260);
        setMinWidth(230);

        resultadoRival.setWrapText(true);
        VBox txtRival = new VBox(2, nomeRival, resultadoRival);
        HBox.setHgrow(txtRival, Priority.ALWAYS);
        HBox adv = new HBox(12, lugarRival, txtRival);
        adv.setAlignment(Pos.CENTER_LEFT);

        adv.getStyleClass().add("kings-rival");

        getChildren().addAll(titulo("Suas armas"), armas, Ui.separadorH(), titulo("Carta do adversário"), adv);
    }

    private static Label titulo(String t) {
        return Ui.rotulo(t, "titulo-painel");
    }

    /** Jogo novo: a carta do adversário virada e o nome dele. */
    void novoJogo(Node escudoRival, String rivalNome) {
        rival = CartaKings.miniVirada(escudoRival);
        lugarRival.getChildren().setAll(rival);
        nomeRival.setText(rivalNome == null ? "" : rivalNome);
        resultadoRival.setText("Ainda não usou.");
        armas.getChildren().clear();
    }

    CartaKings rival() { return rival; }

    /**
     * Uma arma no quadro "Suas armas" (pedido do dono: "deixe isso mais claro"): o nome, um selo de
     * estado ({@code ok} = pode usar, {@code espera} = ainda não, {@code usada}) e uma linha explicando.
     */
    record Arma(String titulo, String selo, String estado, String detalhe) {}

    /** O quadro "Suas armas": um cartão por arma (carta e pênalti do presidente). */
    void armas(Arma... l) {
        armas.getChildren().clear();
        for (Arma a : l) {
            Label selo = Ui.rotulo(a.selo(), "arma-selo", "arma-" + a.estado());
            selo.setMinWidth(Region.USE_PREF_SIZE);
            Label tit = Ui.rotulo(a.titulo(), "arma-titulo");
            tit.setWrapText(true);
            // título e selo na mesma linha; na coluna estreita (multi) o selo desce, sem cortar o título
            javafx.scene.layout.FlowPane topo = new javafx.scene.layout.FlowPane(8, 4, tit, selo);
            topo.setAlignment(Pos.CENTER_LEFT);
            Label det = Ui.rotulo(a.detalhe(), "arma-detalhe");
            det.setWrapText(true);
            VBox card = new VBox(4, topo, det);
            card.getStyleClass().addAll("arma-cartao", "arma-cartao-" + a.estado());
            armas.getChildren().add(card);
        }
    }

    void resultadoRival(String t) { resultadoRival.setText(t); }
}
