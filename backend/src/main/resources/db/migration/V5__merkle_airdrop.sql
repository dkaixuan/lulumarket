-- merkle-airdrop 项目：LLCAirDrop__Claimed 事件历史
CREATE TABLE airdrop_claims (
    id              BIGSERIAL PRIMARY KEY,
    contract        VARCHAR(42) NOT NULL,
    account         VARCHAR(42) NOT NULL,
    amount          NUMERIC(78, 0) NOT NULL,
    tx_hash         VARCHAR(66) NOT NULL,
    log_index       INTEGER NOT NULL,
    block_number    BIGINT NOT NULL,
    claimed_at      TIMESTAMP DEFAULT NOW(),
    UNIQUE(tx_hash, log_index)
);
CREATE INDEX idx_airdrop_claims_contract ON airdrop_claims(LOWER(contract));
CREATE INDEX idx_airdrop_claims_account  ON airdrop_claims(LOWER(account));
CREATE INDEX idx_airdrop_claims_block    ON airdrop_claims(block_number DESC);
