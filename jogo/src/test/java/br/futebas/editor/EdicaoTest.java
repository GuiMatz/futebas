package br.futebas.editor;

import br.futebas.Fixture;
import br.futebas.Jogo;
import br.futebas.competicao.Torneio;
import br.futebas.dados.BancoMundo;
import br.futebas.dados.Db;
import br.futebas.dados.Formato;
import br.futebas.mundo.Clube;
import br.futebas.mundo.Jogador;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Editor: arquivo da edição, aplicação sobre o banco, validação e um jogo novo inteiro com a edição. */
class EdicaoTest {

    private static EstadoEditor estado() {
        Edicao e = new Edicao();
        e.nome = "Teste";
        return new EstadoEditor(Fixture.banco(), e, null);
    }

    @Test
    void jsonIdaEVolta() {
        EstadoEditor s = estado();
        String id = s.criarClube("Atlético Novo", "ENG", null, "eng-2", 62);
        Edicao e2 = Edicao.deJson(s.edicao().paraJson());
        assertEquals(s.edicao().paraJson(), e2.paraJson());
        assertTrue(e2.clube(id).novo);
        assertEquals(AplicadorEdicao.ELENCO_NOVO, e2.jogadores.size());
        assertTrue(e2.proximoJogador > Edicao.ID_JOGADOR_BASE);
    }

    @Test
    void aplicarNaoMexeNoBancoOriginal() {
        BancoMundo base = Fixture.banco();
        int clubes = base.clubes.size(), eng2 = base.participantesIniciais("eng-2").size();
        EstadoEditor s = estado();
        String id = s.criarClube("Clube da Cópia", "ENG", null, "eng-2", 60);
        assertTrue(s.db().clubes.containsKey(id));
        assertFalse(base.clubes.containsKey(id));
        assertEquals(clubes, base.clubes.size());
        assertEquals(eng2, base.participantesIniciais("eng-2").size());
        assertEquals(eng2 + 1, s.db().participantesIniciais("eng-2").size());
    }

    @Test
    void clubeNovoEntraNaDivisaoQueCresce() {
        EstadoEditor s = estado();
        String id = s.criarClube("Real Teste FC", "ENG", null, "eng-2", 63);
        AplicadorEdicao.Resultado r = s.visao();
        assertTrue(r.ok(), r.erros().toString());
        assertTrue(r.db().participantesIniciais("eng-2").contains(id));
        Formato f = AplicadorEdicao.formato(r.db(), "eng-2");
        assertEquals(25, f.participantes, "tamanho da divisão acompanha os clubes");
        assertEquals(AplicadorEdicao.ELENCO_NOVO, s.elenco(id).size());
        Db.Clube c = r.db().clubes.get(id);
        assertEquals("ENG", c.pais());
        assertEquals("REA", c.sigla());
    }

    @Test
    void moverClubeEntreDivisoesMantemUmaSoDivisao() {
        EstadoEditor s = estado();
        String clube = s.db().participantesIniciais("eng-1").get(0);
        s.moverClube(clube, "nacional:ENG", "eng-2");
        BancoMundo db = s.db();
        assertFalse(db.participantesIniciais("eng-1").contains(clube));
        assertTrue(db.participantesIniciais("eng-2").contains(clube));
        assertEquals(19, AplicadorEdicao.formato(db, "eng-1").participantes);
        assertEquals(25, AplicadorEdicao.formato(db, "eng-2").participantes);
        assertEquals("eng-2", s.divisaoNacional(clube));
        assertTrue(s.visao().ok(), s.visao().erros().toString());
        // desfazer volta ao banco
        s.desfazer();
        assertTrue(s.db().participantesIniciais("eng-1").contains(clube));
        assertTrue(s.edicao().vazia());
    }

    @Test
    void novaDivisaoNoMeioEmpurraAsDeBaixoEAcessoBate() {
        EstadoEditor s = estado();
        String nova = s.criarDivisao("Liga Intermediária", "nacional", "ENG", null, 2, Edicao.FORMATO_TURNO);
        List<String> eng2 = new ArrayList<>(s.clubesDe("eng-2"));
        for (int i = 0; i < 8; i++) s.moverClube(eng2.get(i), "nacional:ENG", nova);
        List<Db.Competicao> divs = s.divisoes("nacional:ENG");
        assertEquals(List.of("eng-1", nova, "eng-2"), divs.stream().map(Db.Competicao::id).toList());
        assertEquals(List.of(1, 2, 3), divs.stream().map(AplicadorEdicao::nivel).toList());
        BancoMundo db = s.db();
        assertEquals(AplicadorEdicao.formato(db, "eng-1").rebaixados, AplicadorEdicao.formato(db, nova).promovidos);
        assertEquals(AplicadorEdicao.formato(db, nova).rebaixados, AplicadorEdicao.formato(db, "eng-2").promovidos);
        assertEquals(8, AplicadorEdicao.formato(db, nova).participantes);
        assertEquals(1, AplicadorEdicao.formato(db, nova).fases.get(0).turnos);
        assertNotNull(db.calendario(nova, br.futebas.Balanceamento.ANO_INICIAL), "divisão nova ganha as datas da vizinha");
        assertTrue(s.visao().ok(), s.visao().erros().toString());
        // nível: subir a nova para o topo
        s.definirNivel(nova, 1);
        assertEquals(nova, s.divisoes("nacional:ENG").get(0).id());
    }

    @Test
    void validacoesEmPortugues() {
        EstadoEditor s = estado();
        // divisão com 1 clube
        String nova = s.criarDivisao("Liga Vazia", "nacional", "ENG", null, 3, Edicao.FORMATO_RETURNO);
        s.moverClube(s.clubesDe("eng-2").get(0), "nacional:ENG", nova);
        assertFalse(s.visao().ok());
        assertTrue(s.visao().erros().stream().anyMatch(x -> x.contains("pelo menos 2 clubes")), s.visao().erros().toString());
        // clube de outro país numa divisão
        EstadoEditor s2 = estado();
        String esp = s2.db().participantesIniciais("esp-1").get(0);
        s2.mudar("teste", e -> EstadoEditor.garantirDivisao(e, "eng-1").clubes = new ArrayList<>(List.of(esp, s2.clubesDe("eng-1").get(0))));
        assertTrue(s2.visao().erros().stream().anyMatch(x -> x.contains("não pode jogar")), s2.visao().erros().toString());
        // cai ≠ sobe
        EstadoEditor s3 = estado();
        s3.mudar("teste", e -> {
            EstadoEditor.garantirDivisao(e, "eng-1").caem = 4;
            EstadoEditor.garantirDivisao(e, "eng-2").sobem = 2;
        });
        assertTrue(s3.visao().erros().stream().anyMatch(x -> x.contains("precisam ser iguais")), s3.visao().erros().toString());
        // idade
        EstadoEditor s4 = estado();
        s4.criarJogador("Velho Demais", "BRA", "CA", 1970, 70, null);
        assertTrue(s4.visao().erros().stream().anyMatch(x -> x.contains("anos em " + br.futebas.Balanceamento.ANO_INICIAL)), s4.visao().erros().toString());
        // clube que não existe: o jogador fica sem clube (aviso)
        EstadoEditor s5 = estado();
        int j = s5.criarJogador("Sem Rumo", "BRA", "CA", 2000, 70, "nao-existe");
        assertTrue(s5.visao().ok());
        assertNull(s5.db().jogadores.get(j).clubeId());
        assertFalse(s5.visao().avisos().isEmpty());
    }

    @Test
    void excluirCriacoesEDivisaoDoBanco() {
        EstadoEditor s = estado();
        String id = s.criarClube("Some Logo", "ENG", null, "eng-2", 60);
        s.excluirClube(id);
        assertFalse(s.db().clubes.containsKey(id));
        assertTrue(s.edicao().vazia(), "clube e jogadores criados saem juntos");
        s.excluirDivisao("eng-2");
        assertNull(s.db().competicoes.get("eng-2"));
        assertTrue(s.visao().ok(), s.visao().erros().toString());
        Path tmp;
        try {
            tmp = Files.createTempFile("edicao", ".json");
        } catch (java.io.IOException ex) {
            throw new RuntimeException(ex);
        }
        s.edicao().salvar(tmp);
        Edicao lida = Edicao.carregar(tmp);
        assertEquals(List.of("eng-2"), lida.divisoesRemovidas);
    }

    /**
     * O pedido do dono: jogo novo com clube novo, jogador novo, divisão nova e um clube movido; a
     * temporada inteira roda sem erro e a pirâmide continua coerente na seguinte (e depois de salvar e carregar).
     */
    @Test
    void temporadaInteiraComEdicao() throws Exception {
        BancoMundo base = Fixture.banco();
        EstadoEditor s = estado();
        String novo = s.criarClube("Editor United", "ENG", null, "eng-2", 66);
        int craque = s.criarJogador("Zé do Editor", "BRA", "CA", 2003, 79, novo);
        String movido = s.db().participantesIniciais("eng-1").get(5);
        s.moverClube(movido, "nacional:ENG", "eng-2");
        String div3 = s.criarDivisao("Terceirona Editor", "nacional", "ENG", null, 3, Edicao.FORMATO_RETURNO);
        // 6 clubes da divisão 2 descem para a nova divisão 3
        List<String> eng2 = new ArrayList<>(s.clubesDe("eng-2"));
        eng2.remove(novo);
        eng2.remove(movido);
        for (int i = eng2.size() - 6; i < eng2.size(); i++) s.moverClube(eng2.get(i), "nacional:ENG", div3);
        s.criarClube("Recém-Criado", "ENG", null, div3, 58);
        assertTrue(s.visao().ok(), s.visao().erros().toString());

        String json = s.edicao().paraJson();
        BancoMundo db = AplicadorEdicao.paraJogo(base, json);
        Jogo j = Jogo.novoJogo(db, 11, novo, "Técnico Editor");
        j.marcarEdicao("Teste", json);
        Clube meu = j.meuClube();
        assertEquals("Editor United", meu.nome);
        Integer craqueNoMundo = j.mundo().porDbId.get(craque);
        assertNotNull(craqueNoMundo, "jogador criado entra no mundo");
        assertEquals(novo, j.jogador(craqueNoMundo).clubeId);
        assertEquals(2, j.clube(movido).divisao);
        assertEquals(3, j.clube(s.clubesDe(div3).get(0)).divisao);
        Map<String, Integer> tamanhos = piramide(j, "ENG");
        assertEquals(19, tamanhos.get("eng-1"));

        j.avancarAteFimDaTemporada();
        assertEquals(br.futebas.Balanceamento.ANO_INICIAL + 1, j.ano());
        Map<String, Integer> depois = piramide(j, "ENG");
        assertEquals(tamanhos, depois, "a pirâmide mantém o tamanho de cada divisão de um ano para o outro");
        Torneio t3 = j.mundo().torneio(div3);
        assertNotNull(t3, "a divisão criada é disputada de novo no ano seguinte");
        assertEquals(String.valueOf(br.futebas.Balanceamento.ANO_INICIAL + 1), t3.temporada);
        Torneio ant3 = j.mundo().torneioAnterior(div3);
        assertNotNull(ant3);
        assertTrue(ant3.encerrado, "a divisão criada terminou no ano inicial");
        // quem subiu da divisão 3 está na 2 agora
        int sobem = AplicadorEdicao.formato(db, div3).promovidos;
        assertTrue(sobem > 0);
        for (String id : ant3.classificacao.subList(0, sobem)) assertEquals(2, j.clube(id).divisao, id + " subiu");

        // salvar e carregar: a edição volta junto (clube novo continua no banco do jogo)
        Path save = Files.createTempFile("futebas-editor", ".futebas.json.gz");
        j.salvar(save);
        Jogo lido = Jogo.carregar(save, base);
        assertNotNull(lido.banco().clubes.get(novo), "o banco do jogo carregado tem a edição");
        assertNull(base.clubes.get(novo));
        lido.avancarSemana();
        assertEquals(depois, piramide(lido, "ENG"));
    }

    /** Divisão (id) → clubes dela no torneio atual; e cada clube em uma divisão só. */
    private static Map<String, Integer> piramide(Jogo j, String pais) {
        Map<String, Integer> m = new HashMap<>();
        Set<String> vistos = new HashSet<>();
        for (Torneio t : j.mundo().torneios) {
            if (!"nacional".equals(t.ambito) || !pais.equals(t.pais) || t.divisao == null) continue;
            m.put(t.id, t.participantes.size());
            for (String id : t.participantes) {
                assertTrue(vistos.add(id), id + " em duas divisões");
                Clube c = j.clube(id);
                assertEquals(t.divisao.intValue(), c.divisao, id + " na divisão certa");
            }
            if (t.formato != null && t.formato.participantes != null)
                assertEquals(t.formato.participantes.intValue(), t.participantes.size(), t.id + ": tamanho = formato");
        }
        for (Jogador x : j.mundo().jogadores) if (x.clubeId != null) assertNotNull(j.clube(x.clubeId), "jogador em clube que existe");
        return m;
    }
}
