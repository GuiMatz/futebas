package br.futebas.ui.ferramentas;

import br.futebas.dados.BancoMundo;
import br.futebas.dados.Db;
import br.futebas.editor.EstadoEditor;
import br.futebas.ui.App;
import br.futebas.ui.Sessao;
import br.futebas.ui.comp.Ui;
import br.futebas.ui.editor.TelaEditor;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.io.File;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * PNGs do Editor (abas Clubes, Jogadores e Divisões) com uma edição de exemplo em memória (nada é salvo).
 * Uso: {@code java -cp ... br.futebas.ui.ferramentas.FotoEditor pasta [LxA ...]} (padrão 1366x768 e 1920x1080),
 * rodando na raiz do FUTÉBAS.
 */
public final class FotoEditor {
    private FotoEditor() {}

    public static void main(String[] args) throws Exception {
        File pasta = new File(args.length > 0 ? args[0] : ".");
        pasta.mkdirs();
        String[] tamanhos = args.length > 1 ? java.util.Arrays.copyOfRange(args, 1, args.length) : new String[] {"1366x768", "1920x1080"};
        CountDownLatch ini = new CountDownLatch(1);
        Platform.startup(ini::countDown);
        ini.await(10, TimeUnit.SECONDS);
        Platform.runLater(() -> {
            App.carregarFontes();
            Ui.folhaDeEstilo = App.class.getResource("/br/futebas/ui/tema.css").toExternalForm();
        });

        long t0 = System.nanoTime();
        BancoMundo base = Sessao.bancoBase();
        System.out.printf("[editor] banco em %.1f s%n", (System.nanoTime() - t0) / 1e9);
        EstadoEditor est = new EstadoEditor(base, EstadoEditor.nova(), null);
        List<Db.Competicao> bra = est.divisoes("nacional:BRA");
        String serieB = bra.get(1).id(), serieD = bra.get(bra.size() - 1).id();
        String clube = est.criarClube("Atlético Serrano", "BRA", "RS", serieB, 66);
        int jogador = est.criarJogador("Zé do Editor", "BRA", "CA", 2004, 71, clube);
        String nova = est.criarDivisao("Série E", "nacional", "BRA", null, bra.size() + 1, "returno");
        List<String> daD = est.clubesDe(serieD);
        for (int i = 0; i < 6 && i < daD.size(); i++) est.moverClube(daD.get(daD.size() - 1 - i), "nacional:BRA", nova);
        String movido = est.clubesDe(bra.get(0).id()).get(0);
        est.moverClube(movido, "nacional:BRA", serieB);
        System.out.println("[editor] erros: " + est.visao().erros() + " avisos: " + est.visao().avisos().size());

        for (String t : tamanhos) {
            String[] p = t.split("x");
            double w = Double.parseDouble(p[0]), h = Double.parseDouble(p[1]);
            TelaEditor[] tela = new TelaEditor[1];
            Scene[] cena = new Scene[1];
            Stage[] palco = new Stage[1];
            rodar(() -> {
                tela[0] = new TelaEditor();
                cena[0] = new Scene(tela[0].raiz(), w, h);
                cena[0].getStylesheets().add(Ui.folhaDeEstilo);
                palco[0] = new Stage();
                palco[0].setScene(cena[0]);
                palco[0].setX(-w - 200);
                palco[0].setY(0);
                palco[0].show();
                tela[0].iniciar(est);
            });
            foto(pasta, "clubes-" + t, cena, x -> tela[0].abrirClube(clube));
            foto(pasta, "clubes-real-" + t, cena, x -> tela[0].abrirClube(movido));
            foto(pasta, "jogadores-" + t, cena, x -> tela[0].abrirJogador(jogador));
            foto(pasta, "divisoes-" + t, cena, x -> tela[0].abrirDivisao(nova));
            foto(pasta, "divisoes-serieb-" + t, cena, x -> tela[0].abrirDivisao(serieB));
            rodar(() -> palco[0].close());
        }
        Platform.exit();
    }

    private static void foto(File pasta, String nome, Scene[] cena, Consumer<Void> preparar) throws Exception {
        rodar(() -> preparar.accept(null));
        Thread.sleep(1500);
        rodar(() -> {
            WritableImage img = cena[0].snapshot(null);
            try {
                File f = new File(pasta, nome + ".png");
                ImageIO.write(paraBuffered(img), "png", f);
                System.out.println("[editor] " + f.getAbsolutePath());
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        });
    }

    private static void rodar(Runnable r) throws InterruptedException {
        CountDownLatch l = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                r.run();
            } catch (RuntimeException e) {
                e.printStackTrace();
            } finally {
                l.countDown();
            }
        });
        l.await(60, TimeUnit.SECONDS);
    }

    private static java.awt.image.BufferedImage paraBuffered(WritableImage img) {
        int w = (int) img.getWidth(), h = (int) img.getHeight();
        java.awt.image.BufferedImage b = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var r = img.getPixelReader();
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) b.setRGB(x, y, r.getArgb(x, y));
        return b;
    }
}
