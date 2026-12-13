package br.futebas.dados;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Nomes de competição legíveis: nunca o id cru, divisão no feminino ("Primeira Divisão", não "1º Divisão"). */
class NomesCompeticaoTest {
    @Test
    void idCruViraNomeReal() {
        assertEquals("Premier Soccer League", NomesCompeticao.corrigir("zaf-1", "zaf-1", 1));
        assertEquals("Ligue 1 Mobilis", NomesCompeticao.corrigir("dza-1", "dza-1", 1));
        assertEquals("Saudi First Division", NomesCompeticao.corrigir("sau-2", "sau-2", 2));
        assertEquals("Premier Soccer League", NomesCompeticao.corrigir("zaf-1", null, 1));
    }

    @Test
    void semNomeConhecidoGeraADivisao() {
        assertEquals("Terceira Divisão", NomesCompeticao.corrigir("xyz-3", "xyz-3", 3));
        assertEquals("Segunda Divisão", NomesCompeticao.corrigir("xyz-2", "", null));
    }

    @Test
    void ordinalNoFeminino() {
        assertEquals("Primeira Divisão (Afeganistão)", NomesCompeticao.corrigir("afg-1", "1º Divisão (Afeganistão)", 1));
        assertEquals("Segunda Divisão", NomesCompeticao.corrigir("alb-2", "2º Divisão", 2));
        assertEquals("Quarta Divisão", NomesCompeticao.corrigir("aut-4", "4ª Divisão", 4));
    }

    @Test
    void nomeBomFicaComoEsta() {
        assertEquals("Brasileirão Série A", NomesCompeticao.corrigir("bra-1", "Brasileirão Série A", 1));
        assertEquals("2. Bundesliga", NomesCompeticao.corrigir("deu-2", "2. Bundesliga", 2));
        assertEquals("TFF 1. Lig", NomesCompeticao.corrigir("tur-2", "tur-2", 2));
    }
}
