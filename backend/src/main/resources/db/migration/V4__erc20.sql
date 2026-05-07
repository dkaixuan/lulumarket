-- ERC20 项目：LuLuCoin Mint/Burn/Transfer 事件历史
-- 监听 ERC20 Transfer 事件，根据 from/to 是否 0 地址来分类：
--   from = 0  -> MINT
--   to   = 0  -> BURN
--   otherwise -> TRANSFER
CREATE TABLE erc20_events (
    id              BIGSERIAL PRIMARY KEY,
    contract        VARCHAR(42) NOT NULL,
    event_type      VARCHAR(10) NOT NULL,        -- MINT / BURN / TRANSFER
    from_address    VARCHAR(42) NOT NULL,
    to_address      VARCHAR(42) NOT NULL,
    amount          NUMERIC(78, 0) NOT NULL,
    tx_hash         VARCHAR(66) NOT NULL,
    log_index       INTEGER NOT NULL,
    block_number    BIGINT NOT NULL,
    block_time      TIMESTAMP,
    created_at      TIMESTAMP DEFAULT NOW(),
    UNIQUE(tx_hash, log_index)
);
CREATE INDEX idx_erc20_events_contract ON erc20_events(LOWER(contract));
CREATE INDEX idx_erc20_events_from ON erc20_events(LOWER(from_address));
CREATE INDEX idx_erc20_events_to ON erc20_events(LOWER(to_address));
CREATE INDEX idx_erc20_events_type ON erc20_events(event_type);
CREATE INDEX idx_erc20_events_block ON erc20_events(block_number DESC);
