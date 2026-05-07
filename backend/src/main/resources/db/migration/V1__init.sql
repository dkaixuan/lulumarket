-- 用户表
CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    address       VARCHAR(42) UNIQUE NOT NULL,
    nickname      VARCHAR(50),
    avatar_url    TEXT,
    email         VARCHAR(255),
    created_at    TIMESTAMP DEFAULT NOW(),
    updated_at    TIMESTAMP DEFAULT NOW()
);
CREATE INDEX idx_users_address ON users(LOWER(address));

-- nonce 表（钱包登录防重放）
CREATE TABLE auth_nonces (
    address       VARCHAR(42) NOT NULL,
    nonce         VARCHAR(64) NOT NULL,
    expires_at    TIMESTAMP NOT NULL,
    used          BOOLEAN DEFAULT FALSE,
    PRIMARY KEY(address, nonce)
);
CREATE INDEX idx_nonces_expires ON auth_nonces(expires_at);

-- NFT 元数据表
CREATE TABLE nfts (
    id              BIGSERIAL PRIMARY KEY,
    contract        VARCHAR(42) NOT NULL,
    token_id        NUMERIC(78, 0) NOT NULL,
    owner           VARCHAR(42) NOT NULL,
    name            TEXT,
    description     TEXT,
    image_url       TEXT,
    metadata_uri    TEXT,
    attributes      JSONB,
    rarity_score    NUMERIC(10, 4),
    last_updated    TIMESTAMP DEFAULT NOW(),
    UNIQUE(contract, token_id)
);
CREATE INDEX idx_nfts_owner ON nfts(LOWER(owner));
CREATE INDEX idx_nfts_contract ON nfts(LOWER(contract));

-- 链下挂单表
CREATE TABLE listings (
    id              BIGSERIAL PRIMARY KEY,
    listing_hash    VARCHAR(66) UNIQUE NOT NULL,
    seller          VARCHAR(42) NOT NULL,
    nft_contract    VARCHAR(42) NOT NULL,
    token_id        NUMERIC(78, 0) NOT NULL,
    price_token     VARCHAR(42) NOT NULL,
    price_amount    NUMERIC(78, 0) NOT NULL,
    salt            VARCHAR(66) NOT NULL,
    signature       TEXT NOT NULL,
    expires_at      TIMESTAMP NOT NULL,
    status          VARCHAR(20) DEFAULT 'ACTIVE',
    created_at      TIMESTAMP DEFAULT NOW(),
    updated_at      TIMESTAMP DEFAULT NOW()
);
CREATE INDEX idx_listings_status_expires ON listings(status, expires_at);
CREATE INDEX idx_listings_nft ON listings(LOWER(nft_contract), token_id);
CREATE INDEX idx_listings_seller ON listings(LOWER(seller));

-- 成交订单表
CREATE TABLE orders (
    id                  BIGSERIAL PRIMARY KEY,
    listing_id          BIGINT REFERENCES listings(id),
    listing_hash        VARCHAR(66),
    buyer               VARCHAR(42) NOT NULL,
    seller              VARCHAR(42) NOT NULL,
    tx_hash             VARCHAR(66) NOT NULL,
    log_index           INTEGER NOT NULL,
    block_number        BIGINT NOT NULL,
    nft_contract        VARCHAR(42) NOT NULL,
    token_id            NUMERIC(78, 0) NOT NULL,
    price_token         VARCHAR(42),
    price_amount        NUMERIC(78, 0) NOT NULL,
    platform_fee        NUMERIC(78, 0),
    status              VARCHAR(20) DEFAULT 'CONFIRMED',
    created_at          TIMESTAMP DEFAULT NOW(),
    UNIQUE(tx_hash, log_index)
);
CREATE INDEX idx_orders_buyer ON orders(LOWER(buyer));
CREATE INDEX idx_orders_seller ON orders(LOWER(seller));
CREATE INDEX idx_orders_nft ON orders(LOWER(nft_contract), token_id);

-- 链上转账记录
CREATE TABLE transfers (
    id              BIGSERIAL PRIMARY KEY,
    chain_id        INTEGER NOT NULL,
    tx_hash         VARCHAR(66) NOT NULL,
    log_index       INTEGER NOT NULL,
    block_number    BIGINT NOT NULL,
    block_time      TIMESTAMP,
    contract        VARCHAR(42),
    from_address    VARCHAR(42) NOT NULL,
    to_address      VARCHAR(42) NOT NULL,
    token_id        NUMERIC(78, 0),
    amount          NUMERIC(78, 0),
    type            VARCHAR(20),
    UNIQUE(tx_hash, log_index)
);
CREATE INDEX idx_transfers_from ON transfers(LOWER(from_address));
CREATE INDEX idx_transfers_to ON transfers(LOWER(to_address));
CREATE INDEX idx_transfers_block ON transfers(block_number);

-- 索引器游标
CREATE TABLE index_cursors (
    id              BIGSERIAL PRIMARY KEY,
    chain_id        INTEGER NOT NULL,
    contract_address VARCHAR(42),
    cursor_name     VARCHAR(50) NOT NULL,
    last_block      BIGINT NOT NULL,
    last_block_hash VARCHAR(66),
    updated_at      TIMESTAMP DEFAULT NOW(),
    UNIQUE(chain_id, contract_address, cursor_name)
);

-- 已索引的区块（用于 reorg 检测）
CREATE TABLE indexed_blocks (
    chain_id     INTEGER NOT NULL,
    block_number BIGINT NOT NULL,
    block_hash   VARCHAR(66) NOT NULL,
    indexed_at   TIMESTAMP DEFAULT NOW(),
    PRIMARY KEY(chain_id, block_number)
);
