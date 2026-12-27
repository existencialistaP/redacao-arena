package com.redacaoarena.player;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "jogador")
public class Jogador {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 40)
    private String nickname;

    @Column(name = "nickname_lower", nullable = false, length = 40)
    private String nicknameLower;

    @Column(name = "device_token_hash", nullable = false, length = 128)
    private String deviceTokenHash;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    protected Jogador() {}

    public Jogador(String nickname, String nicknameLower, String deviceTokenHash) {
        this.nickname = nickname;
        this.nicknameLower = nicknameLower;
        this.deviceTokenHash = deviceTokenHash;
        this.criadoEm = Instant.now();
    }

    public UUID getId() { return id; }
    public String getNickname() { return nickname; }
    public String getNicknameLower() { return nicknameLower; }
    public String getDeviceTokenHash() { return deviceTokenHash; }
    public Instant getCriadoEm() { return criadoEm; }
}
