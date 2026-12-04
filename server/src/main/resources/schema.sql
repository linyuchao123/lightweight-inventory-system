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

-- 单据单头：采购入库单 / 销售出库单共用，type 区分；status 为草稿 / 已审核。
CREATE TABLE IF NOT EXISTS doc (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no        VARCHAR(32)   NOT NULL,
    type          VARCHAR(16)   NOT NULL,
    party_id      BIGINT        NOT NULL,
    warehouse_id  BIGINT        NOT NULL,
    status        VARCHAR(16)   NOT NULL,
    total_amount  DECIMAL(14,2) NOT NULL DEFAULT 0.00,
    request_id    VARCHAR(64)  NULL,
    created_by    VARCHAR(64)   NOT NULL,
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    approved_by   VARCHAR(64)   NULL,
    approved_at   DATETIME      NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_doc_no (doc_no),
    UNIQUE KEY uk_doc_request (request_id),
    KEY idx_doc_type_status (type, status),
    KEY idx_doc_creator (created_by)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 单据明细：小计由服务端按 quantity × unit_price 计算，不信任客户端传值。
CREATE TABLE IF NOT EXISTS doc_item (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    doc_id      BIGINT        NOT NULL,
    product_id  BIGINT        NOT NULL,
    quantity    INT           NOT NULL,
    unit_price  DECIMAL(12,2) NOT NULL,
    subtotal    DECIMAL(14,2) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_item_doc (doc_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 单号当日序号：靠主键行锁 + LAST_INSERT_ID 在事务内原子自增。
CREATE TABLE IF NOT EXISTS doc_seq (
    day       VARCHAR(8)  NOT NULL,
    type      VARCHAR(16) NOT NULL,
    next_val  INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (day, type)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 库存余额按（商品，仓库）维度；仅审核改变。
CREATE TABLE IF NOT EXISTS stock_balance (
    id           BIGINT NOT NULL AUTO_INCREMENT,
    product_id   BIGINT NOT NULL,
    warehouse_id BIGINT NOT NULL,
    quantity     INT    NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_balance (product_id, warehouse_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 库存流水：每次余额变动一条，含变动前 / 后余额，可追溯到单号与审核人。
CREATE TABLE IF NOT EXISTS stock_ledger (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    product_id   BIGINT       NOT NULL,
    warehouse_id BIGINT       NOT NULL,
    change_type  VARCHAR(16)  NOT NULL,
    quantity     INT          NOT NULL,
    before_qty   INT          NOT NULL,
    after_qty    INT          NOT NULL,
    doc_no       VARCHAR(32)  NOT NULL,
    approved_by  VARCHAR(64)  NOT NULL,
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_ledger_doc (doc_no),
    KEY idx_ledger_product (product_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 操作留痕：记录登录、审核、档案变更等系统操作，是与库存流水不同的审计概念。
CREATE TABLE IF NOT EXISTS audit_log (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    action_type VARCHAR(32)  NOT NULL,
    operator    VARCHAR(64)  NOT NULL,
    detail      VARCHAR(255) NOT NULL DEFAULT '',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_audit_type (action_type),
    KEY idx_audit_created (created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 用户个人资料：与账号（sys_user）分开存储，避免在既有表上做 ALTER，保证 schema.sql 幂等。
CREATE TABLE IF NOT EXISTS user_profile (
    user_id     BIGINT       NOT NULL,
    real_name   VARCHAR(64)  NOT NULL DEFAULT '',
    phone       VARCHAR(32)  NOT NULL DEFAULT '',
    email       VARCHAR(128) NOT NULL DEFAULT '',
    note        VARCHAR(255) NOT NULL DEFAULT '',
    avatar_path VARCHAR(255) NOT NULL DEFAULT '',
    PRIMARY KEY (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
