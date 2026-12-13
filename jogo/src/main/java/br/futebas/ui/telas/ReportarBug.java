package br.futebas.ui.telas;

import br.futebas.ui.comp.Ui;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Line;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * "REPORTAR BUGS" (pedido do dono, 11/12/2026): botão de joaninha no cantinho do menu que abre uma tela
 * para a pessoa escrever o bug. O relato vira um arquivo de texto em Documentos\FUTEBAS\bugs (nada é
 * enviado pela internet), com a versão do jogo e o sistema para ajudar a achar o problema.
 */
public final class ReportarBug {
    private ReportarBug() {}

    static final List<String> AREAS = List.of("Partida", "Kings League", "Escalação", "Mercado e contratos", "Telas e visual",
            "Travamento ou erro", "Outro");

    /** Pasta dos relatos: %USERPROFILE%\Documents\FUTEBAS\bugs. */
    public static Path pasta() {
        return Paths.get(System.getProperty("user.home"), "Documents", "FUTEBAS", "bugs");
    }

    /** O botão redondo com a joaninha, para o canto do menu. */
    public static Button botao() {
        Button b = new Button();
        b.setGraphic(joaninha(13));
        b.getStyleClass().add("bug-botao");
        b.setTooltip(new Tooltip("Reportar bug"));
        b.setFocusTraversable(false);
        b.setOnAction(e -> abrir());
        return b;
    }

    /** Joaninha desenhada (vetor, sem imagem): casco vermelho com pintas, cabeça preta e antenas. */
    static Node joaninha(double r) {
        Circle cabeca = new Circle(0, -r * 0.95, r * 0.5, Color.web("#15171a"));
        Line a1 = new Line(-r * 0.2, -r * 1.3, -r * 0.55, -r * 1.75), a2 = new Line(r * 0.2, -r * 1.3, r * 0.55, -r * 1.75);
        for (Line a : List.of(a1, a2)) {
            a.setStroke(Color.web("#15171a"));
            a.setStrokeWidth(Math.max(1.2, r * 0.12));
        }
        Ellipse casco = new Ellipse(0, 0, r, r * 1.05);
        casco.setFill(Color.web("#e0322b"));
        casco.setStroke(Color.web("#15171a"));
        casco.setStrokeWidth(Math.max(1, r * 0.1));
        Line meio = new Line(0, -r * 1.0, 0, r * 1.0);
        meio.setStroke(Color.web("#15171a"));
        meio.setStrokeWidth(Math.max(1, r * 0.1));
        Group g = new Group(a1, a2, cabeca, casco, meio);
        double[][] pintas = {{-0.48, -0.35, 0.2}, {0.48, -0.35, 0.2}, {-0.5, 0.4, 0.17}, {0.5, 0.4, 0.17}, {-0.2, 0.75, 0.12}, {0.2, 0.75, 0.12}};
        for (double[] p : pintas) g.getChildren().add(new Circle(p[0] * r, p[1] * r, p[2] * r, Color.web("#15171a")));
        Circle brilho = new Circle(-r * 0.45, -r * 0.62, r * 0.12, Color.web("#ffffff", 0.55));
        g.getChildren().add(brilho);
        return g;
    }

    /** Abre a tela de relato; "Enviar relato" grava o arquivo e mostra onde ficou. */
    public static void abrir() {
        Label titulo = Ui.rotulo("Encontrou algo errado? Conte o que aconteceu.", "texto-medio");
        ComboBox<String> area = new ComboBox<>();
        area.getItems().setAll(AREAS);
        area.getSelectionModel().select(0);
        area.setMaxWidth(Double.MAX_VALUE);
        TextArea oque = new TextArea();
        oque.setPromptText("O que aconteceu? Ex.: o placar mostrou o gol antes do pênalti ser batido.");
        oque.setWrapText(true);
        oque.setPrefRowCount(6);
        TextArea como = new TextArea();
        como.setPromptText("Como fazer acontecer de novo? (opcional) Ex.: Kings, modo dois técnicos, 2ª rodada.");
        como.setWrapText(true);
        como.setPrefRowCount(3);
        Label aviso = Ui.rotulo("O relato fica salvo no seu computador, em Documentos\\FUTEBAS\\bugs. Nada é enviado pela internet.", "texto-pequeno");
        aviso.setWrapText(true);
        Node icone = joaninha(16);
        Label tit = Ui.rotulo("REPORTAR BUGS", "bug-titulo");
        javafx.scene.layout.HBox topo = new javafx.scene.layout.HBox(14, new javafx.scene.layout.StackPane(icone), new VBox(2, tit, titulo));
        topo.setAlignment(Pos.CENTER_LEFT);
        VBox v = new VBox(10, topo, Ui.rotulo("Onde foi", "rotulo-campo"), area, Ui.rotulo("O que aconteceu", "rotulo-campo"), oque,
                Ui.rotulo("Como reproduzir", "rotulo-campo"), como, aviso);
        v.getStyleClass().add("bug-tela");
        v.setPrefWidth(560);
        javafx.application.Platform.runLater(oque::requestFocus);
        while (true) {
            int r = Ui.modal("Reportar bug", v, "Enviar relato", "Cancelar");
            if (r != 0) return;
            if (oque.getText() == null || oque.getText().isBlank()) {
                Ui.informar("Reportar bug", "Escreva o que aconteceu antes de enviar.");
                continue;
            }
            try {
                Path p = salvar(area.getValue(), oque.getText(), como.getText());
                Ui.informar("Relato salvo", "Obrigado! O relato foi salvo em:\n" + p);
            } catch (Exception ex) {
                Ui.informar("Não deu para salvar", "Erro ao gravar o relato: " + ex.getMessage());
            }
            return;
        }
    }

    /** Grava o relato em texto (UTF-8) com data, versão, sistema e Java. */
    public static Path salvar(String area, String oque, String como) throws java.io.IOException {
        LocalDateTime agora = LocalDateTime.now();
        Path dir = pasta();
        Files.createDirectories(dir);
        Path p = dir.resolve("bug-" + agora.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".txt");
        String v = ReportarBug.class.getPackage() != null ? ReportarBug.class.getPackage().getImplementationVersion() : null;
        String txt = "FUTÉBAS — relato de bug\n"
                + "Data: " + agora.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) + "\n"
                + "Versão: " + (v == null ? "dev" : v) + "\n"
                + "Sistema: " + System.getProperty("os.name") + " " + System.getProperty("os.version") + " · Java " + System.getProperty("java.version") + "\n"
                + "Onde foi: " + (area == null ? "-" : area) + "\n\n"
                + "O que aconteceu:\n" + oque.strip() + "\n\n"
                + "Como reproduzir:\n" + (como == null || como.isBlank() ? "-" : como.strip()) + "\n";
        Files.writeString(p, txt, StandardCharsets.UTF_8);
        return p;
    }
}
