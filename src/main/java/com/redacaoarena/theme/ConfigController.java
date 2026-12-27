package com.redacaoarena.theme;

import com.redacaoarena.config.ProvedoresProperties;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ConfigController {

    private final TemaService temas;
    private final ProvedoresProperties provedores;

    public ConfigController(TemaService temas, ProvedoresProperties provedores) {
        this.temas = temas;
        this.provedores = provedores;
    }

    public record CriterioView(String id, String nome, int nivelMaximo, double pontosMaximo) {}
    public record GeneroView(String id, String nome, String descricao) {}
    public record ModalidadeView(
        String id, String nome, int linhasMinimas, int linhasMaximas,
        double totalMaximoCurto, double totalMaximoLongo,
        List<CriterioView> criterios, List<GeneroView> generos) {}
    public record ProvedorView(String id, String nome, String modelo) {}
    public record ConfigView(List<ModalidadeView> modalidades, List<ProvedorView> provedores) {}

    @GetMapping("/api/config")
    ConfigView config() {
        List<ModalidadeView> modalidades = List.of(Modalidade.values()).stream()
            .map(m -> new ModalidadeView(
                m.getId(), m.getNome(), m.getLinhasMinimas(), m.getLinhasMaximas(),
                m.totalMaximo(5), m.totalMaximo(30),
                m.getCriterios().stream()
                    .map(c -> new CriterioView(c.id(), c.nome(), c.nivelMaximo(),
                        m.criterioPontosMaximo(c, 30)))
                    .toList(),
                temas.generosDaModalidade(m).stream()
                    .map(g -> new GeneroView(g.getId().toString(), g.getNome(), g.getDescricao()))
                    .toList()))
            .toList();
        List<ProvedorView> prov = provedores.habilitados().stream()
            .map(p -> new ProvedorView(p.getId(), p.getName(), p.getModel()))
            .toList();
        return new ConfigView(modalidades, prov);
    }
}
