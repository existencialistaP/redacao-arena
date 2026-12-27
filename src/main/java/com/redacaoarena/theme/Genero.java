package com.redacaoarena.theme;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "genero")
public class Genero {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Modalidade modalidade;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(columnDefinition = "text")
    private String descricao;

    protected Genero() {}

    public Genero(Modalidade modalidade, String nome, String descricao) {
        this.modalidade = modalidade;
        this.nome = nome;
        this.descricao = descricao;
    }

    public UUID getId() { return id; }
    public Modalidade getModalidade() { return modalidade; }
    public String getNome() { return nome; }
    public String getDescricao() { return descricao; }
}
