package br.futebas.ui.telas;

import br.futebas.ui.comp.Ui;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * A linha do tempo do jogo da Kings (11/12/2026, pedido do dono: "mais visualmente fácil de entender"):
 * os 40 minutos numa barra só, com as fases marcadas na proporção do tempo — rampa (0–5), 7 contra 7,
 * gol duplo (17–20), dado (20–23), 7 contra 7 e match ball/shoot out (36+) —, o minuto de início de
 * cada fase embaixo, o trecho já jogado preenchido e a fase de agora destacada. Usada no placar da
 * Kings ao vivo e no quadro da Kings do multi-treinador.
 */
final class LinhaTempoKings extends VBox {
    /** {início, fim} de cada fase (minutos) e o tipo (classe de cor). */
    private static final int[][] FAIXAS = {{0, 5}, {5, 17}, {17, 20}, {20, 23}, {23, 36}, {36, 40}};
    private static final String[] TIPOS = {"rampa", "normal", "gol_duplo", "dado", "normal", "match_ball"};
    private static final String[] NOMES = {"RAMPA", "7 CONTRA 7", "GOL x2", "DADO", "7 CONTRA 7", "MATCH BALL"};

    private final StackPane[] faixa = new StackPane[FAIXAS.length];
    private final Label[] rotulo = new Label[FAIXAS.length];
    private final DoubleProperty[] cheio = new DoubleProperty[FAIXAS.length];

    LinhaTempoKings() {
        super(3);
        getStyleClass().add("kings-linha-tempo");
        GridPane barras = new GridPane(), minutos = new GridPane();
        barras.setHgap(3);
        minutos.setHgap(3);
        for (int i = 0; i < FAIXAS.length; i++) {
            double pct = 100.0 * (FAIXAS[i][1] - FAIXAS[i][0]) / 40;
            for (GridPane g : new GridPane[] {barras, minutos}) {
                ColumnConstraints c = new ColumnConstraints();
                c.setPercentWidth(pct);
                c.setHgrow(Priority.ALWAYS);
                c.setHalignment(HPos.LEFT);
                g.getColumnConstraints().add(c);
            }
            Region fundo = new Region(), preenchido = new Region();
            fundo.getStyleClass().addAll("kings-seg-fundo", "kings-seg-" + TIPOS[i]);
            preenchido.getStyleClass().addAll("kings-seg-cheio", "kings-seg-" + TIPOS[i]);
            fundo.setMaxWidth(Double.MAX_VALUE);
            cheio[i] = new SimpleDoubleProperty(0);
            StackPane s = new StackPane();
            preenchido.maxWidthProperty().bind(s.widthProperty().multiply(cheio[i]));
            preenchido.prefWidthProperty().bind(preenchido.maxWidthProperty());
            preenchido.setMinWidth(0);
            Label r = Ui.rotulo(NOMES[i], "kings-seg-rotulo");
            r.setMinWidth(0);
            r.setMaxWidth(Double.MAX_VALUE);
            r.setAlignment(Pos.CENTER);
            s.getChildren().addAll(fundo, preenchido, r);
            StackPane.setAlignment(preenchido, Pos.CENTER_LEFT);
            s.getStyleClass().add("kings-seg");
            s.setMinWidth(0);
            faixa[i] = s;
            rotulo[i] = r;
            barras.add(s, i, 0);
            Label m = Ui.rotulo(FAIXAS[i][0] + "'", "kings-seg-minuto");
            minutos.add(m, i, 0);
        }
        getChildren().addAll(barras, minutos);
    }

    /**
     * O minuto e a fase de agora ({@code fase} como no motor: rampa, normal, gol_duplo, dado,
     * match_ball); {@code shootout}: o desempate é no shoot out (a última faixa vira "SHOOT OUT");
     * {@code dado}: o resultado do dado ("2v2"), quando já saiu.
     */
    void atualizar(int minuto, String fase, boolean shootout, String dado) {
        int atual = -1;
        for (int i = 0; i < FAIXAS.length; i++) {
            int a = FAIXAS[i][0], b = FAIXAS[i][1];
            double f = i == FAIXAS.length - 1 ? (minuto >= 36 ? 1 : 0) : Math.max(0, Math.min(1, (double) (minuto - a) / (b - a)));
            cheio[i].set(f);
            if (minuto >= a && (minuto < b || i == FAIXAS.length - 1)) atual = i;
        }
        // a fase do motor manda (no intervalo, no 20', ainda é gol duplo até o dado rolar): o destaque bate com o selo
        if (fase != null) switch (fase) {
            case "rampa" -> atual = 0;
            case "gol_duplo" -> atual = 2;
            case "dado" -> atual = 3;
            case "match_ball" -> atual = 5;
            default -> { }
        }
        rotulo[3].setText(dado == null || dado.isBlank() ? "DADO" : "DADO " + dado);
        rotulo[5].setText(shootout ? "SHOOT OUT" : "MATCH BALL");
        for (int i = 0; i < FAIXAS.length; i++) {
            faixa[i].getStyleClass().remove("atual");
            if (i == atual) faixa[i].getStyleClass().add("atual");
        }
        faixa[5].getStyleClass().remove("kings-seg-shootout");
        if (shootout) faixa[5].getStyleClass().add("kings-seg-shootout");
    }
}
