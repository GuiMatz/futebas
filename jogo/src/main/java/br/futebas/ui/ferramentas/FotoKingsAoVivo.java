package br.futebas.ui.ferramentas;

import br.futebas.Jogo;
import br.futebas.competicao.Partida;
import br.futebas.competicao.Torneio;
import br.futebas.dados.BancoMundo;
import br.futebas.kings.AoVivoKings;
import br.futebas.kings.LigaKings;
import br.futebas.kings.MotorKings;
import br.futebas.mundo.Mundo;
import br.futebas.mundo.Rng;
import br.futebas.partida.ResultadoPartida;
import br.futebas.ui.App;
import br.futebas.ui.Sessao;
import br.futebas.ui.comp.Ui;
import br.futebas.ui.modelo.AcompanhamentoKings;
import br.futebas.ui.telas.KingsAoVivo;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Fotos do jogo da Kings ao vivo (a tela {@link KingsAoVivo}) num jogo de verdade da carreira da Kings,
 * no modo automático: rampa (1v1, 3v3), 7v7 com carta e presidente usados, gol duplo, dado, 7v7 do 2º
 * tempo, match ball e fim; num 2º jogo (empate no min 36), o shoot out. Escolhe as sementes simulando
 * antes sem tela (o motor é determinístico). Uso:
 * {@code FotoKingsAoVivo [pasta] [prefixo=antes] [largura=1600] [altura=900]}.
 */
public final class FotoKingsAoVivo {
    private FotoKingsAoVivo() {}

    static File pasta;
    static String prefixo;
    static Scene cena;

    public static void main(String[] args) throws Exception {
        pasta = new File(args.length > 0 ? args[0] : "kings-fotos");
        prefixo = args.length > 1 ? args[1] : "antes";
        int w = args.length > 2 ? Integer.parseInt(args[2]) : 1600, h = args.length > 3 ? Integer.parseInt(args[3]) : 900;
        pasta.mkdirs();
        App.automatico = true;
        AcompanhamentoKings.msAutomatico = 60;
        Ui.semDialogos = true;
        BancoMundo db = Sessao.banco();
        String timeId = null;
        for (var kt : db.kingsTimes.values()) if ("kings-brasil".equals(kt.ligaId())) {
            timeId = kt.id();
            break;
        }
        if (timeId == null) timeId = db.kingsTimes.keySet().iterator().next();
        Jogo jogo = Jogo.novoJogoKings(db, 1995, null, timeId, "Técnico de Teste");
        Mundo m = jogo.mundo();
        // o próximo jogo do time do técnico (o mesmo que a tela acha); sem jogo marcado ainda, avança as semanas
        String meu = m.tecnico.kingsTimeId;
        Partida p = null;
        LigaKings liga = null;
        for (int semana = 0; semana < 80 && p == null; semana++) {
            for (LigaKings l : m.kings)
                for (Torneio t : l.competicoes)
                    for (Partida q : t.partidas)
                        if (!q.jogada && q.envolve(meu) && (p == null || q.sa < p.sa || q.sa == p.sa && q.data < p.data)) {
                            p = q;
                            liga = l;
                        }
            if (p == null) jogo.avancarSemana();
        }
        if (p == null) throw new IllegalStateException("sem jogo da Kings para o técnico");
        LigaKings.TimeKings a = liga.time(p.mandante), b = liga.time(p.visitante);
        int lado = meu.equals(p.mandante) ? 0 : 1;
        System.out.println("[kings] " + a.nome + " x " + b.nome + " (técnico: lado " + lado + ")");
        // sementes: uma que termina no match ball e uma que vai ao shoot out
        long semMb = -1, semSo = -1;
        for (long s = 1; s < 400 && (semMb < 0 || semSo < 0); s++) {
            ResultadoPartida r = MotorKings.simular(a, b, liga.regras, new Rng(s), true, roteiro(lado, null, Set.of()), lado == 0, lado == 1);
            boolean so = r.penaltisMandante != null;
            int gols = r.golsMandante + r.golsVisitante;
            if (so && semSo < 0) semSo = s;
            if (!so && semMb < 0 && gols >= 8 && gols <= 12) semMb = s;
        }
        System.out.println("[kings] sementes: match ball " + semMb + ", shoot out " + semSo);

        CountDownLatch ini = new CountDownLatch(1);
        Platform.startup(ini::countDown);
        ini.await(10, TimeUnit.SECONDS);
        KingsAoVivo[] tela = new KingsAoVivo[1];
        CountDownLatch pronto = new CountDownLatch(1);
        Platform.runLater(() -> {
            App.carregarFontes();
            String css = App.class.getResource("/br/futebas/ui/tema.css").toExternalForm();
            Ui.folhaDeEstilo = css;
            tela[0] = new KingsAoVivo(m);
            tela[0].sessao(new Sessao(jogo, null));
            cena = new Scene(tela[0], w, h);
            cena.getStylesheets().add(css);
            Stage st = new Stage();
            st.setScene(cena);
            st.show();
            pronto.countDown();
        });
        pronto.await(20, TimeUnit.SECONDS);
        LigaKings.RegrasKings regras = liga.regras;
        jogoN = 0;
        MotorKings.simular(a, b, regras, new Rng(semMb), true,
                roteiro(lado, tela[0], Set.of(0, 2, 8, 12, 18, 21, 30)), lado == 0, lado == 1);
        MotorKings.simular(a, b, regras, new Rng(semSo), true, roteiro(lado, tela[0], Set.of()), lado == 0, lado == 1);
        Platform.exit();
        System.exit(0);
    }

    static int jogoN;

    /**
     * O técnico (lado {@code lado}) usa a carta no 6' e o presidente no 7' (os efeitos aparecem na tela);
     * com {@code tela}, repassa tudo a ela e tira as fotos nos minutos pedidos, no match ball, no shoot out e no fim.
     */
    static AoVivoKings roteiro(int lado, KingsAoVivo tela, Set<Integer> fotos) {
        int n = ++jogoN;
        int[] disputas = {0};
        return new AoVivoKings() {
            @Override
            public void minuto(ControleKings c) {
                if (tela != null) tela.minuto(c);
                if (fotos.contains(c.minuto())) foto(n, String.format("%02d-min%02d-%s", c.minuto(), c.minuto(), c.fase()));
                if (c.minuto() == 6 && c.podeUsarCarta(lado)) c.usarCarta(lado, null, null);
                if (c.minuto() == 7 && c.podePenaltiPresidente(lado)) c.cobrarPenaltiPresidente(lado);
                if (c.minuto() == 9 && tela != null && fotos.contains(8)) foto(n, "09-efeitos");
            }

            @Override
            public void pausa(ControleKings c, String motivo) {
                if (tela == null) return;
                if ("fim".equals(motivo)) {
                    // a tela espera 1,5 s no fim (automático) e some: foto antes
                    new Thread(() -> {
                        dormir(700);
                        foto(n, "99-fim");
                    }).start();
                    tela.pausa(c, motivo);
                    return;
                }
                tela.pausa(c, motivo);
                if ("match_ball".equals(motivo)) foto(n, "40-match-ball");
                if ("shootouts".equals(motivo)) foto(n, "40-shoot-out-inicio");
                if ("intervalo".equals(motivo)) foto(n, "19-intervalo");
                if ("dado".equals(motivo)) foto(n, "20-dado");
            }

            @Override
            public void cobranca(ControleKings c, Cobranca k) {
                if (tela == null) return;
                tela.cobranca(c, k);
                if ("disputa".equals(k.tipo()) && ++disputas[0] == 6) foto(n, "41-shoot-out");
                if ("penalti_presidente".equals(k.tipo()) && c.minuto() == 7) foto(n, "07-presidente");
            }

            @Override
            public List<String> ordemShootout(int l, List<LigaKings.AtletaKings> sugestao) {
                return tela == null ? null : tela.ordemShootout(l, sugestao);
            }
        };
    }

    static void dormir(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Foto da cena (na thread da tela, depois do que já está na fila). */
    static void foto(int jogo, String nome) {
        dormir(250);
        CountDownLatch l = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                WritableImage img = cena.snapshot(null);
                File f = new File(pasta, prefixo + "-j" + jogo + "-" + nome + ".png");
                ImageIO.write(converter(img), "png", f);
                System.out.println("[foto] " + f.getName());
            } catch (Exception x) {
                x.printStackTrace();
            } finally {
                l.countDown();
            }
        });
        try {
            l.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static BufferedImage converter(WritableImage img) {
        int w = (int) img.getWidth(), h = (int) img.getHeight();
        BufferedImage bi = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader r = img.getPixelReader();
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) bi.setRGB(x, y, r.getArgb(x, y));
        return bi;
    }
}
