-- Schema inicial (spec §9) + genero, rating_criterio e job_correcao.

CREATE TABLE jogador (
    id UUID PRIMARY KEY,
    nickname VARCHAR(40) NOT NULL,
    nickname_lower VARCHAR(40) NOT NULL,
    device_token_hash VARCHAR(128) NOT NULL,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_jogador_nickname_lower ON jogador (nickname_lower);
CREATE UNIQUE INDEX uq_jogador_token_hash ON jogador (device_token_hash);

CREATE TABLE genero (
    id UUID PRIMARY KEY,
    modalidade VARCHAR(20) NOT NULL,
    nome VARCHAR(120) NOT NULL,
    descricao TEXT
);

CREATE TABLE tema (
    id UUID PRIMARY KEY,
    modalidade VARCHAR(20) NOT NULL,
    genero_id UUID NOT NULL REFERENCES genero (id),
    titulo VARCHAR(200) NOT NULL,
    enunciado TEXT NOT NULL,
    textos_apoio TEXT
);

CREATE TABLE partida (
    id UUID PRIMARY KEY,
    modalidade VARCHAR(20) NOT NULL,
    tema_id UUID REFERENCES tema (id),
    modo VARCHAR(20) NOT NULL CHECK (modo IN ('PRIVADA', 'MATCHMAKING')),
    codigo_sala VARCHAR(6),
    status VARCHAR(20) NOT NULL CHECK (status IN
        ('WAITING_OPPONENT', 'WRITING', 'CORRECTING', 'FINISHED', 'CANCELLED', 'ERROR')),
    deadline_escrita TIMESTAMPTZ,
    criada_em TIMESTAMPTZ NOT NULL DEFAULT now(),
    iniciada_em TIMESTAMPTZ,
    finalizada_em TIMESTAMPTZ,
    vencedor_id UUID REFERENCES jogador (id),
    vale_elo BOOLEAN NOT NULL DEFAULT true,
    suspeita BOOLEAN NOT NULL DEFAULT false
);
CREATE UNIQUE INDEX uq_partida_codigo_sala ON partida (codigo_sala) WHERE codigo_sala IS NOT NULL;

CREATE TABLE participante (
    partida_id UUID NOT NULL REFERENCES partida (id),
    jogador_id UUID NOT NULL REFERENCES jogador (id),
    slot INT NOT NULL,
    rascunho_texto TEXT,
    rascunho_atualizado_em TIMESTAMPTZ,
    status VARCHAR(20) NOT NULL CHECK (status IN
        ('ESCREVENDO', 'RASCUNHO_SALVO', 'SUBMETIDO', 'CORRIGIDO', 'FALHA_DE_CORRECAO')),
    PRIMARY KEY (partida_id, jogador_id),
    UNIQUE (partida_id, slot)
);

CREATE TABLE submissao (
    partida_id UUID NOT NULL,
    jogador_id UUID NOT NULL,
    texto TEXT NOT NULL,
    linhas_contadas INT NOT NULL,
    caracteres INT NOT NULL,
    enviada_em TIMESTAMPTZ NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    PRIMARY KEY (partida_id, jogador_id),
    UNIQUE (idempotency_key),
    FOREIGN KEY (partida_id, jogador_id) REFERENCES participante (partida_id, jogador_id)
);

CREATE TABLE avaliacao (
    id UUID PRIMARY KEY,
    submissao_partida_id UUID NOT NULL,
    submissao_jogador_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDENTE', 'CONCLUIDA', 'FALHA')),
    provedor VARCHAR(40),
    modelo VARCHAR(120),
    latencia_ms BIGINT,
    json_bruto_hash VARCHAR(64),
    total NUMERIC(8, 2),
    total_maximo NUMERIC(8, 2),
    percentual NUMERIC(6, 4),
    anulada BOOLEAN,
    motivos_anulacao TEXT[],
    confianca NUMERIC(6, 4),
    diagnostico TEXT,
    pontos_fortes TEXT[],
    pontos_fracos TEXT[],
    plano_melhoria TEXT[],
    reescrita JSONB,
    transcricao TEXT,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT now(),
    atualizado_em TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (submissao_partida_id, submissao_jogador_id),
    FOREIGN KEY (submissao_partida_id, submissao_jogador_id)
        REFERENCES submissao (partida_id, jogador_id)
);

CREATE TABLE criterio_resultado (
    avaliacao_id UUID NOT NULL REFERENCES avaliacao (id),
    criterio_id VARCHAR(10) NOT NULL,
    valor NUMERIC(8, 2) NOT NULL,
    pontos NUMERIC(8, 2) NOT NULL,
    maximo NUMERIC(8, 2) NOT NULL,
    justificativa TEXT,
    evidencias TEXT[],
    como_melhorar TEXT,
    PRIMARY KEY (avaliacao_id, criterio_id)
);

CREATE TABLE elo (
    jogador_id UUID NOT NULL REFERENCES jogador (id),
    modalidade VARCHAR(20) NOT NULL,
    rating NUMERIC(10, 2) NOT NULL DEFAULT 1200,
    partidas INT NOT NULL DEFAULT 0,
    PRIMARY KEY (jogador_id, modalidade)
);

CREATE TABLE rating_criterio (
    jogador_id UUID NOT NULL REFERENCES jogador (id),
    modalidade VARCHAR(20) NOT NULL,
    criterio_id VARCHAR(10) NOT NULL,
    rating NUMERIC(10, 2) NOT NULL DEFAULT 1200,
    partidas INT NOT NULL DEFAULT 0,
    PRIMARY KEY (jogador_id, modalidade, criterio_id)
);

CREATE TABLE elo_historico (
    id UUID PRIMARY KEY,
    jogador_id UUID NOT NULL REFERENCES jogador (id),
    partida_id UUID NOT NULL REFERENCES partida (id),
    modalidade VARCHAR(20) NOT NULL,
    tipo VARCHAR(20) NOT NULL CHECK (tipo IN ('GLOBAL', 'CRITERIO')),
    criterio_id VARCHAR(10),
    rating_antes NUMERIC(10, 2) NOT NULL,
    rating_depois NUMERIC(10, 2) NOT NULL,
    delta NUMERIC(10, 2) NOT NULL,
    resultado VARCHAR(20) NOT NULL,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE job_correcao (
    id UUID PRIMARY KEY,
    partida_id UUID NOT NULL REFERENCES partida (id),
    jogador_id UUID NOT NULL REFERENCES jogador (id),
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'RUNNING', 'DONE', 'FAILED', 'ERROR')),
    tentativas INT NOT NULL DEFAULT 0,
    proxima_tentativa_em TIMESTAMPTZ NOT NULL DEFAULT now(),
    ultimo_erro TEXT,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT now(),
    atualizado_em TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (partida_id, jogador_id)
);
CREATE INDEX ix_job_correcao_claim ON job_correcao (status, proxima_tentativa_em);
CREATE INDEX ix_partida_status_deadline ON partida (status, deadline_escrita);
