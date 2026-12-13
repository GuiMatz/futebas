package br.futebas.dados;

/**
 * O esquema v2 do banco mestre {@code dados/mundo.sqlite} (docs/arquitetura-v2.md). O jogo só
 * lê o banco; este texto serve para os testes e para o banco fictício.
 */
public final class Esquema {
    private Esquema() {}

    public static final int VERSAO = 2;

    public static final String DDL = """
        CREATE TABLE fontes (id INTEGER PRIMARY KEY, url TEXT UNIQUE NOT NULL, tipo TEXT, titulo TEXT, acessado_em TEXT, confiabilidade INTEGER, licenca TEXT);
        CREATE TABLE paises (
          id TEXT PRIMARY KEY, nome TEXT NOT NULL, confederacao TEXT, calendario TEXT NOT NULL,
          bandeira_png TEXT, ranking_fifa INTEGER, cor1 TEXT, cor2 TEXT);
        CREATE TABLE clubes (
          id TEXT PRIMARY KEY, nome TEXT NOT NULL, nome_completo TEXT, sigla TEXT,
          cidade TEXT, uf TEXT, pais TEXT NOT NULL, fundacao TEXT, cor1 TEXT, cor2 TEXT,
          estadio TEXT, capacidade INTEGER, reputacao REAL, torcida REAL, orcamento_ref INTEGER,
          escudo_png TEXT, escudo_fonte TEXT, escudo_licenca TEXT, tm_id INTEGER, wikidata TEXT, rival_ids TEXT);
        CREATE TABLE clube_fontes (clube_id TEXT, fonte_id INTEGER, PRIMARY KEY (clube_id, fonte_id));
        CREATE TABLE jogadores (
          id INTEGER PRIMARY KEY, nome TEXT NOT NULL, nome_conhecido TEXT NOT NULL, nascimento TEXT,
          pais TEXT NOT NULL, pais2 TEXT, posicao TEXT NOT NULL, posicoes_sec TEXT, pe TEXT, altura INTEGER,
          clube_id TEXT, emprestado_de TEXT, contrato_ate TEXT, camisa INTEGER, valor_mercado INTEGER,
          forca INTEGER NOT NULL, potencial INTEGER NOT NULL, atributos TEXT, caracteristicas TEXT,
          origem TEXT NOT NULL, tm_id INTEGER, wikidata TEXT, ea_id INTEGER,
          foto_png TEXT, foto_fonte TEXT, foto_licenca TEXT, conflito TEXT);
        CREATE TABLE jogador_fontes (jogador_id INTEGER, fonte_id INTEGER, PRIMARY KEY (jogador_id, fonte_id));
        CREATE TABLE ligas_clubes (competicao_id TEXT, temporada TEXT, clube_id TEXT, PRIMARY KEY (competicao_id, temporada, clube_id));
        CREATE TABLE tabelas_iniciais (competicao_id TEXT, temporada TEXT, fase TEXT, grupo TEXT, clube_id TEXT,
          j INT, v INT, e INT, d INT, gp INT, gc INT, pts INT, fonte TEXT);
        CREATE TABLE competicoes (
          id TEXT PRIMARY KEY, nome TEXT NOT NULL, ambito TEXT NOT NULL, pais TEXT, uf TEXT,
          confederacao TEXT, divisao INTEGER, calendario TEXT, logo_png TEXT);
        CREATE TABLE formatos (competicao_id TEXT, valido_de INTEGER, valido_ate INTEGER, formato TEXT NOT NULL, fontes TEXT NOT NULL);
        CREATE TABLE calendarios (pais TEXT, competicao_id TEXT, temporada TEXT, de TEXT, ate TEXT, fontes TEXT);
        CREATE TABLE regras (regra TEXT, valor TEXT, valido_de TEXT, ambito TEXT, fonte TEXT);
        CREATE TABLE selecoes (pais TEXT PRIMARY KEY, tecnico TEXT, ranking_fifa INTEGER, classificada_copa_2026 INTEGER,
          grupo_copa_2026 TEXT, fonte TEXT);
        CREATE TABLE kings_ligas (id TEXT PRIMARY KEY, nome TEXT, pais TEXT, inicio TEXT, regras TEXT, draft TEXT, fontes TEXT, logo_png TEXT);
        CREATE TABLE kings_times (id TEXT PRIMARY KEY, liga_id TEXT, nome TEXT, presidente TEXT, escudo_png TEXT, cor1 TEXT, cor2 TEXT, fonte TEXT);
        CREATE TABLE kings_elencos (time_id TEXT, temporada TEXT, jogador_id INTEGER, nome_fonte TEXT, tipo TEXT, fonte TEXT);
        CREATE TABLE nomes_gerados (pais TEXT, tipo TEXT, nome TEXT, freq INTEGER);
        CREATE TABLE meta (chave TEXT PRIMARY KEY, valor TEXT);
        """;
}
