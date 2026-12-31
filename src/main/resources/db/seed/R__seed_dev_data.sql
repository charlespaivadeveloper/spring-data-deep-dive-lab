-- Repeatable migration (R__ prefix): re-runs whenever this file's checksum changes.
-- DO NOT rename this file — Flyway tracks repeatable migrations by filename; a rename
-- creates a new entry in the history table and orphans the old one.
--
-- Idempotent: each account block is guarded by NOT EXISTS so re-runs on unchanged
-- data perform zero inserts.
--
-- Fixed conta_id values (use these in curl / REST-client exploration):
--   Conta Alfa : a0000001-0000-0000-0000-000000000001  (334 rows, spread over ~30 days)
--   Conta Beta : b0000002-0000-0000-0000-000000000002  (333 rows, spread over ~60 days)
--   Conta Gama : c0000003-0000-0000-0000-000000000003  (333 rows, spread over ~7 days)
--   Total      : 1 000 rows

DO $$
DECLARE
    v_alfa UUID := 'a0000001-0000-0000-0000-000000000001';
    v_beta UUID := 'b0000002-0000-0000-0000-000000000002';
    v_gama UUID := 'c0000003-0000-0000-0000-000000000003';
BEGIN

    IF NOT EXISTS (SELECT 1 FROM transacoes WHERE conta_id = v_alfa LIMIT 1) THEN
        INSERT INTO transacoes (conta_id, categoria, valor_cents, criado_em)
        SELECT
            v_alfa,
            CASE (n % 3) WHEN 0 THEN 'PIX' WHEN 1 THEN 'TED' ELSE 'DOC' END,
            (1000 + (n % 50) * 1000)::bigint,
            now() - make_interval(secs => n * 7800)
        FROM generate_series(1, 334) AS gs(n);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM transacoes WHERE conta_id = v_beta LIMIT 1) THEN
        INSERT INTO transacoes (conta_id, categoria, valor_cents, criado_em)
        SELECT
            v_beta,
            CASE (n % 3) WHEN 0 THEN 'PIX' WHEN 1 THEN 'TED' ELSE 'DOC' END,
            (500 + (n % 100) * 500)::bigint,
            now() - make_interval(secs => n * 15600)
        FROM generate_series(1, 333) AS gs(n);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM transacoes WHERE conta_id = v_gama LIMIT 1) THEN
        INSERT INTO transacoes (conta_id, categoria, valor_cents, criado_em)
        SELECT
            v_gama,
            CASE (n % 3) WHEN 0 THEN 'PIX' WHEN 1 THEN 'TED' ELSE 'DOC' END,
            (2000 + (n % 20) * 2000)::bigint,
            now() - make_interval(secs => n * 1800)
        FROM generate_series(1, 333) AS gs(n);
    END IF;

END;
$$;
