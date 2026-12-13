package br.futebas.partida;

import br.futebas.mundo.Posicao;

/** Um jogador numa partida: posição natural, vaga em que joga, força do dia e energia ao vivo. */
public final class Escalado {
    public final int id;
    public final String nome;
    public final Posicao natural;
    public Posicao vaga;
    /** Força do dia (já com moral e com a energia com que chegou ao jogo). */
    public final double forca;
    /** Rendimento na vaga calculado pelo escalador (posições secundárias); < 0 = usar a tabela. */
    public double encaixe = -1;
    /**
     * Energia (0–100). Antes do jogo, a do jogador; durante o jogo o motor a gasta minuto a minuto
     * (como no Brasfoot: mais com a idade, o estilo intenso e a marcação pesada).
     */
    public double energia = 100;
    /** Energia ao entrar em campo (o cansaço do jogo é a queda desde então); < 0 = ainda não entrou. */
    public double energiaInicio = -1;
    /** Ano de nascimento (0 = desconhecido: o motor usa a idade média). */
    public int anoNasc;
    /** Fôlego: fator do cansaço no rendimento (1 = inteiro). O motor recalcula a cada minuto. */
    public double folego = 1.0;
    /**
     * Características do jogador que o motor usa (máscara de bits {@code T_*}, de
     * {@code Caracteristica.mascara}): finalização, cabeceio, velocidade... 0 = nenhuma (times sintéticos e virtuais).
     */
    public int tracos;

    public static final int T_FINALIZACAO = 1, T_CABECEIO = 1 << 1, T_VELOCIDADE = 1 << 2, T_DRIBLE = 1 << 3, T_PASSE = 1 << 4,
            T_CRUZAMENTO = 1 << 5, T_RESISTENCIA = 1 << 6, T_CHUTE_LONGE = 1 << 7, T_FALTA = 1 << 8, T_PENALTI = 1 << 9,
            T_REFLEXO = 1 << 10, T_COLOCACAO = 1 << 11, T_SAIDA_GOL = 1 << 12, T_DEFESA_PENALTI = 1 << 13;

    /** Tem a característica {@code t} ({@code T_*})? */
    public boolean tem(int t) {
        return (tracos & t) != 0;
    }

    public Escalado(int id, String nome, Posicao natural, Posicao vaga, double forca) {
        this.id = id;
        this.nome = nome;
        this.natural = natural;
        this.vaga = vaga;
        this.forca = forca;
    }

    /** Cópia com outra vaga e força (substituição, lesão): leva a energia, o ano de nascimento e o fôlego. */
    public Escalado copia(Posicao novaVaga, double novaForca, boolean manterEncaixe) {
        Escalado e = new Escalado(id, nome, natural, novaVaga, novaForca);
        if (manterEncaixe) e.encaixe = encaixe;
        e.energia = energia;
        e.energiaInicio = energiaInicio;
        e.anoNasc = anoNasc;
        e.folego = folego;
        e.tracos = tracos;
        return e;
    }

    /** O que o jogador rende na vaga em que foi escalado, sem o cansaço do jogo. */
    public double rendeInteiro() {
        double f = encaixe >= 0 ? encaixe : natural.encaixe(vaga);
        if (f <= 0) f = vaga == Posicao.GOL || natural == Posicao.GOL ? 0.35 : 0.7;
        return forca * f;
    }

    /** O que o jogador rende agora (com o cansaço do jogo). */
    public double rende() {
        return rendeInteiro() * folego;
    }
}
