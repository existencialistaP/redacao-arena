package com.redacaoarena.theme;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "tema")
public class Tema {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Modalidade modalidade;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "genero_id", nullable = false)
    private Genero genero;

    @Column(nullable = false, length = 200)
    private String titulo;

    @Column(nullable = false, columnDefinition = "text")
    private String enunciado;

    @Column(columnDefinition = "text")
    private String textosApoio;

    protected Tema() {}

    public Tema(Modalidade modalidade, Genero genero, String titulo, String enunciado, String textosApoio) {
        this.modalidade = modalidade;
        this.genero = genero;
        this.titulo = titulo;
        this.enunciado = enunciado;
        this.textosApoio = textosApoio;
    }

    public UUID getId() { return id; }
    public Modalidade getModalidade() { return modalidade; }
    public Genero getGenero() { return genero; }
    public String getTitulo() { return titulo; }
    public String getEnunciado() { return enunciado; }
    public String getTextosApoio() { return textosApoio; }
}
