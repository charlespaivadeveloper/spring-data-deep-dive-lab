CREATE TABLE transacoes (
    id              BIGSERIAL PRIMARY KEY,
    conta_id        UUID NOT NULL,
    categoria       VARCHAR(40) NOT NULL,
    valor_cents     BIGINT NOT NULL,
    criado_em       TIMESTAMPTZ NOT NULL DEFAULT now(),
    versao          BIGINT NOT NULL DEFAULT 0
);

-- Índice composto ideal para Keyset Scrolling:
-- Filtro (conta_id) + Ordenação estável (criado_em DESC, id DESC)
CREATE INDEX idx_transacoes_conta_keyset
    ON transacoes (conta_id, criado_em DESC, id DESC);

CREATE TABLE outbox_eventos (
    id              UUID PRIMARY KEY,
    aggregate_id    UUID NOT NULL,
    payload         TEXT NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDENTE',
    criado_em       TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Índice parcial para polling rápido de eventos pendentes
CREATE INDEX idx_outbox_pendentes
    ON outbox_eventos (criado_em ASC)
    WHERE status = 'PENDENTE';
