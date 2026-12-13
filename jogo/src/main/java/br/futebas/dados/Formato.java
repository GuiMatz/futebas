package br.futebas.dados;

import java.util.ArrayList;
import java.util.List;

/**
 * Formato de uma competição num período (JSON da coluna {@code formatos.formato}, seção 2 de
 * docs/arquitetura.md). Os nomes dos campos seguem o JSON; todos podem faltar.
 */
public class Formato {
    public Integer participantes;
    public Integer pontos_vitoria;
    public List<String> desempates;
    public List<Fase> fases;
    public Integer rebaixados;
    public Integer promovidos;
    public List<Vaga> vagas;
    public String observacoes;

    public static class Fase {
        public String nome;
        /** pontos_corridos | grupos | mata_mata | quadrangular | liga_suica | especial */
        public String tipo;
        public Integer turnos;
        public Integer grupos;
        public Integer classificam;
        public Integer participantes;
        public Boolean ida_volta;
        public Boolean gol_fora;
        /** penaltis | melhor_campanha | visitante | prorrogacao_penaltis */
        public String desempate;
        public Boolean mando_melhor_campanha;
        /**
         * 1x8 | sorteio | pares (consecutivos na ordem de entrada; o 1º manda) | potes (1ª metade × 2ª metade
         * sorteada; a 1ª metade decide em casa) | chave (chave fixa: vencedores de confrontos vizinhos da fase anterior)
         */
        public String chaveamento;
        public Boolean final_jogo_unico;
        public String observacoes;
        /** Para fases "especial": a aproximação pesquisada que o motor deve usar. */
        public Fase fallback;
        /** Grupos: quantos melhores terceiros colocados também avançam (Copa do Mundo 2026: 8). */
        public Integer melhores_terceiros;
        /** liga_suica: jogos de cada clube na tabela única (Champions 2024+: 8). */
        public Integer jogos;
        /**
         * Liga suíça (UEFA): jogos por clube, classificados direto ao mata-mata (total) e faixa do play-off [de, até].
         * Em fase de grupos, {@code classificam_direto} é POR GRUPO: esses pulam a fase seguinte (play-off) e
         * entram duas fases depois (Sul-Americana: o 1º de cada grupo vai direto às oitavas).
         */
        public Integer jogos_por_clube, classificam_direto;
        public List<Integer> playoff;
        /** Clubes que estreiam nesta fase (Copa do Brasil 2026: os da Série A entram na 5ª fase). */
        public Integer entram;
        /**
         * Clubes que estreiam nesta fase vindos de OUTRA competição do mesmo ano, resolvidos quando a fase
         * começa (Sul-Americana: 4 eliminados da 3ª fase da Libertadores nos grupos, 8 terceiros dos grupos
         * da Libertadores nos playoffs). Não contam em {@link #entram} (que sai da lista de participantes).
         */
        public Integer entram_externos;
        /** De onde vêm os {@link #entram_externos}: "competicao:tipo", tipo = terceiros_grupos | eliminados_previa. */
        public String origem_externos;
        /** Sorteio de grupos sem dois clubes do mesmo país no mesmo grupo (CONMEBOL). */
        public Boolean separar_paises;

        private static final java.util.regex.Pattern ESTREANTES = java.util.regex.Pattern.compile("\\(\\s*(\\d+)\\s*\\+\\s*(\\d+)");

        /** Estreantes da fase: o campo {@code entram} ou, sem ele, o "(N + M ...)" do nome. */
        public int novos() {
            if (entram != null) return Math.max(0, entram);
            if (nome == null) return 0;
            java.util.regex.Matcher mt = ESTREANTES.matcher(nome);
            return mt.find() ? Integer.parseInt(mt.group(2)) : 0;
        }

        public Fase() {}

        /** Cópia rasa (sem o fallback). */
        public Fase copia() {
            Fase f = new Fase(nome, tipo);
            f.turnos = turnos; f.grupos = grupos; f.classificam = classificam; f.participantes = participantes;
            f.ida_volta = ida_volta; f.gol_fora = gol_fora; f.desempate = desempate; f.mando_melhor_campanha = mando_melhor_campanha;
            f.chaveamento = chaveamento; f.final_jogo_unico = final_jogo_unico; f.observacoes = observacoes;
            f.melhores_terceiros = melhores_terceiros; f.jogos = jogos;
            f.jogos_por_clube = jogos_por_clube; f.classificam_direto = classificam_direto; f.playoff = playoff; f.entram = entram;
            f.entram_externos = entram_externos; f.origem_externos = origem_externos; f.separar_paises = separar_paises;
            return f;
        }

        public Fase(String nome, String tipo) {
            this.nome = nome;
            this.tipo = tipo;
        }
    }

    public static class Vaga {
        public String para;
        public List<Integer> posicoes;
    }

    /** Total de clubes que estreiam depois da 1ª fase (0 = todos começam juntos). */
    public int estreantesDepois() {
        int s = 0;
        List<Fase> f = fasesOuPadrao();
        for (int i = 1; i < f.size(); i++) s += f.get(i).novos();
        return s;
    }

    public List<String> desempatesOuPadrao() {
        if (desempates == null || desempates.isEmpty()) {
            return List.of("pontos", "vitorias", "saldo", "gols_pro", "confronto_direto", "sorteio");
        }
        return desempates;
    }

    public List<Fase> fasesOuPadrao() {
        if (fases == null || fases.isEmpty()) {
            List<Fase> l = new ArrayList<>();
            Fase f = new Fase("Turno único", "pontos_corridos");
            f.turnos = 2;
            l.add(f);
            return l;
        }
        return fases;
    }
}
