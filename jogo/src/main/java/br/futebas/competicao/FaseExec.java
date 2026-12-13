package br.futebas.competicao;

import br.futebas.dados.Formato;

import java.util.ArrayList;
import java.util.List;

/** Uma fase de um torneio em andamento. */
public class FaseExec {
    public int indice;
    public String nome;
    /** pontos_corridos | grupos | mata_mata (quadrangular vira grupos de 4; especial cai no mais próximo). */
    public String tipo;
    public Formato.Fase def;
    public int entrantes;
    /** Liga suíça com play-off: quantos vão direto à fase seguinte ao play-off (top N). */
    public int diretos;
    /** Clubes que estreiam nesta fase (entradas escalonadas); os demais vêm da fase anterior. */
    public List<String> estreantes = new ArrayList<>();
    public int saida;
    public int turnos = 1;
    public int numGrupos = 1;
    /** Grupos: classificados por grupo e melhores terceiros (Copa de 48). */
    public int porGrupo = 1, terceiros;
    /** liga_suica: jogos de cada clube. */
    public int jogosLiga;
    public int dataInicial, numDatas;
    public boolean iniciada, concluida;
    public List<String> clubes = new ArrayList<>();
    public List<List<String>> grupos = new ArrayList<>();
    /** Partidas da fase (as mesmas de Torneio.partidas; não vão para o arquivo salvo). */
    public transient List<Partida> partidas = new ArrayList<>();
    // mata-mata
    public List<String> vivos = new ArrayList<>();
    public List<Confronto> confrontos = new ArrayList<>();
    public int rodadasMata;
    public int pernas = 1;
    /** Classificados para a fase seguinte, do melhor para o pior. */
    public List<String> classificados = new ArrayList<>();
    /**
     * Fase lateral do rebaixamento (quadrangular do rebaixamento do Gauchão, Grupo X do Carioca, Decisão do
     * Descenso do Maranhense): os eliminados da fase {@link #origem} jogam nas mesmas datas do mata-mata do
     * título, sem mexer nele; os últimos dela caem. Saves antigos não têm o campo (false = fase comum).
     */
    public boolean lateral;
    /** Fase de onde vêm os clubes da fase lateral (-1 = nenhuma). */
    public int origem = -1;
    /** Fase lateral: posições de cada grupo da origem que entram ("5º e 6º de cada grupo"); 0 = não dito. */
    public int origemDe, origemAte;
    /** Fase lateral: os k últimos de cada grupo da origem entram ("2 últimos de cada grupo"); 0 = não dito. */
    public int origemUltimos;
    /**
     * Grupos por faixa de colocação da fase anterior (hexagonal do título / do rebaixamento do Equador, grupo
     * do título / de rebaixamento das ligas europeias): o grupo i leva as posições da faixa i, sem sorteio.
     */
    public boolean faixas;
    public List<Integer> tamanhosFaixas = new ArrayList<>();
    /** A tabela desta fase começa com a campanha da fase anterior ("pontos mantidos/herdados"). */
    public boolean herdaPontos;
    /**
     * Liga grande demais para tabela única, dividida em grupos (Regionalliga, National 2, Serie D): a
     * classificação final intercala as posições dos grupos (os 1ºs, depois os 2ºs...), então quem sobe são os
     * líderes e quem cai são os últimos de cada grupo. Saves antigos: false (tabela única como antes).
     */
    public boolean regional;

    public FaseExec() {}

    public boolean mataMata() { return "mata_mata".equals(tipo); }
}
