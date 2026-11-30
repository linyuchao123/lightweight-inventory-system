CREATE TABLE IF NOT EXISTS sys_user (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    username      VARCHAR(64)  NOT NULL,
    password_hash VARCHAR(128) NOT NULL,
    role          VARCHAR(32)  NOT NULL,
    enabled       TINYINT      NOT NULL DEFAULT 1,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_user_username (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE IF NOT EXISTS product (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    code            VARCHAR(64)   NOT NULL,
    name            VARCHAR(128)  NOT NULL,
    spec            VARCHAR(128)  NOT NULL DEFAULT '',
    unit            VARCHAR(32)   NOT NULL DEFAULT '',
    reference_price DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    safety_stock    INT           NOT NULL DEFAULT 0,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_product_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE IF NOT EXISTS party (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    type       VARCHAR(16)  NOT NULL,
    name       VARCHAR(128) NOT NULL,
    contact    VARCHAR(64)  NOT NULL DEFAULT '',
    phone      VARCHAR(32)  NOT NULL DEFAULT '',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_party_type (type)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE IF NOT EXISTS warehouse (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    code       VARCHAR(64)  NOT NULL,
    name       VARCHAR(128) NOT NULL,
    location   VARCHAR(128) NOT NULL DEFAULT '',
    is_default TINYINT      NOT NULL DEFAULT 0,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_warehouse_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
