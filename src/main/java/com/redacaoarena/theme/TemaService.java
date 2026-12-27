package com.redacaoarena.theme;

import com.redacaoarena.common.ApiException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TemaService {

    private final TemaRepository temas;
    private final GeneroRepository generos;

    public TemaService(TemaRepository temas, GeneroRepository generos) {
        this.temas = temas;
        this.generos = generos;
    }

    @Transactional(readOnly = true)
    public Tema sortear(Modalidade modalidade) {
        List<Tema> candidatos = temas.findByModalidade(modalidade);
        if (candidatos.isEmpty()) {
            throw ApiException.naoProcessavel("SEM_TEMA",
                "Nenhum tema cadastrado para a modalidade " + modalidade.getId());
        }
        return candidatos.get((int) (Math.random() * candidatos.size()));
    }

    @Transactional(readOnly = true)
    public Tema buscar(UUID id) {
        return temas.findById(id)
            .orElseThrow(() -> ApiException.naoEncontrado("TEMA_NAO_ENCONTRADO", "Tema não encontrado"));
    }

    @Transactional(readOnly = true)
    public List<Genero> generosDaModalidade(Modalidade modalidade) {
        return generos.findByModalidade(modalidade);
    }
}
