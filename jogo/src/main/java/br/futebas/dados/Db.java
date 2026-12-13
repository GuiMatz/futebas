package br.futebas.dados;

import java.time.LocalDate;
import java.util.List;

/** Linhas imutáveis lidas do banco mestre v2 (uma por tabela). */
public final class Db {
    private Db() {}

    public record Fonte(int id, String url, String tipo, String titulo, String acessadoEm, Integer confiabilidade) {}

    /** País. {@code calendario}: 'ano' (jan–dez) ou 'europeu' (ago–mai). */
    public record Pais(String id, String nome, String confederacao, String calendario, String bandeiraPng,
                       Integer rankingFifa, String cor1, String cor2) {
        public boolean europeu() { return "europeu".equalsIgnoreCase(calendario); }
    }

    public record Clube(String id, String nome, String nomeCompleto, String sigla, String cidade, String uf, String pais,
                        String fundacao, String cor1, String cor2, String estadio, Integer capacidade,
                        Double reputacao, Double torcida, Long orcamentoRef, String escudoPng, List<String> rivais) {}

    /**
     * Jogador v2: já vem com clube em 1/jan/2026, contrato, força/potencial (escala 1–99),
     * atributos opcionais (ordem do motor, ver {@code Posicao.ATRIBUTOS}; null = gerar) e foto.
     */
    public record Jogador(int id, String nome, String nomeConhecido, String nascimento, String pais, String pais2,
                          String posicao, List<String> posicoesSec, String pe, Integer altura, String clubeId,
                          String emprestadoDe, String contratoAte, Integer camisa, Long valorMercado, int forca,
                          int potencial, float[] atributos, List<String> caracteristicas, String origem,
                          String fotoPng, int numFontes) {
        public boolean real() { return "real".equalsIgnoreCase(origem); }

        public int anoNascimento() { return Db.ano(nascimento, 2000); }

        public int diaDoAno() {
            try {
                return LocalDate.parse(nascimento.substring(0, 10)).getDayOfYear();
            } catch (RuntimeException e) {
                return 1;
            }
        }

        public String nomeExibicao() { return br.futebas.mundo.NomeCurto.de(nome, nomeConhecido); }
    }

    /** Quem disputa cada competição na temporada inicial ('2026' ou '2025/26'). */
    public record LigaClube(String competicaoId, String temporada, String clubeId) {}

    /** Tabela real em 1/jan/2026 (ligas agosto–maio em andamento). */
    public record TabelaInicial(String competicaoId, String temporada, String fase, String grupo, String clubeId,
                                int j, int v, int e, int d, int gp, int gc, int pts) {}

    /** {@code ambito}: nacional | copa_nacional | estadual | continental | selecoes | kings. */
    public record Competicao(String id, String nome, String ambito, String pais, String uf, String confederacao,
                             Integer divisao, String calendario, String logoPng) {}

    public record FormatoLinha(String competicaoId, int validoDe, Integer validoAte, Formato formato, String fontes) {
        public boolean valeEm(int ano) { return validoDe <= ano && (validoAte == null || ano <= validoAte); }
    }

    /** Datas reais de uma competição numa temporada. */
    public record CalendarioLinha(String pais, String competicaoId, String temporada, String de, String ate) {}

    public record Regra(String regra, String valor, String validoDe, String ambito, String fonte) {}

    public record Selecao(String pais, String tecnico, Integer rankingFifa, boolean classificadaCopa2026,
                          String grupoCopa2026) {}

    public record KingsLiga(String id, String nome, String pais, String inicio, String regrasJson, String draftJson,
                            String fontes, String logoPng) {}

    public record KingsTime(String id, String ligaId, String nome, String presidente, String escudoPng, String cor1,
                            String cor2, String fonte) {}

    public record KingsElenco(String timeId, String temporada, Integer jogadorId, String nomeFonte, String tipo,
                              String fonte) {}

    /** Nome real de jogador do país (prenome | sobrenome), para os jogadores gerados. */
    public record Nome(String pais, String tipo, String nome, int freq) {}

    /** Camada histórica (v2.1): carreira real até 2026 (de um jogador ativo ou de uma lenda). */
    public record Carreira(Integer jogadorId, Integer lendaId, String clubeId, String clubeNome, String clubePais,
                           Integer anoInicio, Integer anoFim, boolean emprestimo, Integer jogos, Integer gols, Integer fonteId) {}

    /** Lenda: jogador histórico já aposentado. */
    public record Lenda(int id, String nome, String nomeConhecido, String nascimento, String falecimento, String pais, String posicao,
                        Integer forcaAuge, Double fama, String fotoPng, String wikidata, String resumo, Integer fonteId) {}

    /** Melhor 11 histórico de um clube (real até 2026). */
    public record OnzeHistorico(String clubeId, String posicaoSlot, Integer ordem, Integer lendaId, Integer jogadorId, String criterio) {}

    /** Campeão real até 2025/26. */
    public record CampeaoHistorico(String competicaoId, String temporada, String campeaoClubeId, String campeaoNome,
                                   String viceClubeId, String viceNome, Integer fonteId) {}

    /** Técnico real (tabela {@code tecnicos}): do clube ou da seleção. */
    public record Tecnico(int id, String nome, String pais, String clubeId, String selecao, String origem, Integer fonteId) {}

    /** Primeiro número de 4 dígitos de um texto de data ("2026-03-01", "2025/26" → 2025). */
    public static int ano(String texto, int padrao) {
        if (texto == null || texto.length() < 4) return padrao;
        try {
            return Integer.parseInt(texto.substring(0, 4));
        } catch (NumberFormatException e) {
            return padrao;
        }
    }

    public static LocalDate data(String texto) {
        if (texto == null || texto.length() < 10) return null;
        try {
            return LocalDate.parse(texto.substring(0, 10));
        } catch (RuntimeException e) {
            return null;
        }
    }
}
