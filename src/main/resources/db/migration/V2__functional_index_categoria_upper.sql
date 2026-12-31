-- Suporte a filtro de categoria case-insensitive sargable
--
-- A query gerada pelo service e agora:
--   WHERE UPPER(categoria) = ?          (parametro ja enviado em uppercase pelo Java)
-- em vez de:
--   WHERE UPPER(categoria) = UPPER(?)   (funcao no lado direito impede uso do indice)
--
-- Este indice funcional permite que o planner use Index Scan quando conta_id + categoria
-- estao ativos simultaneamente. Sem este indice, o filtro de categoria degrada para um
-- filter pos-scan em cima do idx_transacoes_conta_keyset.
CREATE INDEX idx_transacoes_conta_categoria_upper
    ON transacoes (conta_id, UPPER(categoria));
