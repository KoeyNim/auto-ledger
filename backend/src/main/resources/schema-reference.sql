-- [참고용 DDL 스키마] (JPA ddl-auto: update 설정에 의해 자동 생성됩니다)

-- 1. 카테고리 (항목) 테이블
CREATE TABLE IF NOT EXISTS category (
    category_id   BIGINT AUTO_INCREMENT PRIMARY KEY,
    name          VARCHAR(50) NOT NULL COMMENT '항목명 (식비, 카페, 교통비, 급여 등)',
    tx_type       VARCHAR(10) NOT NULL COMMENT '구분 (INCOME: 수입, EXPENSE: 지출, TRANSFER: 이체)',
    color_code    VARCHAR(10) DEFAULT '#3B82F6' COMMENT 'UI 뱃지 색상',
    sort_order    INT DEFAULT 0
);

-- 2. 키워드 기반 자동 분류 규칙 테이블
CREATE TABLE IF NOT EXISTS category_rule (
    rule_id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    keyword       VARCHAR(100) NOT NULL UNIQUE COMMENT '포함 키워드 (예: 스타벅스, 택시, 쿠팡)',
    category_id   BIGINT NOT NULL COMMENT '매칭될 카테고리 ID',
    priority      INT DEFAULT 10 COMMENT '우선순위 (낮을수록 먼저 적용)',
    CONSTRAINT fk_rule_category FOREIGN KEY (category_id) REFERENCES category (category_id)
);

-- 3. 가계부 거래 내역 테이블
CREATE TABLE IF NOT EXISTS ledger_transaction (
    tx_id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    tx_date        DATETIME NOT NULL COMMENT '거래 일시',
    tx_type        VARCHAR(10) NOT NULL COMMENT 'INCOME / EXPENSE / TRANSFER',
    amount         BIGINT NOT NULL COMMENT '거래 금액',
    store_name     VARCHAR(200) NOT NULL COMMENT '가맹점명 / 적요',
    payment_method VARCHAR(100) COMMENT '결제수단 / 계좌명 (예: 신한카드, 토스뱅크)',
    category_id    BIGINT NULL COMMENT '분류된 카테고리 (NULL이면 미분류 상태)',
    memo           VARCHAR(500) COMMENT '사용자 메모',
    source_type    VARCHAR(20) NOT NULL COMMENT '데이터 출처 (EMAIL, EXCEL, MANUAL)',
    dedup_hash     VARCHAR(64) NOT NULL UNIQUE COMMENT '중복방지 SHA-256 해시 (일시+금액+가맹점+결제수단)',
    created_at     DATETIME DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_tx_category FOREIGN KEY (category_id) REFERENCES category (category_id)
);

CREATE INDEX IF NOT EXISTS idx_tx_date ON ledger_transaction(tx_date);
CREATE INDEX IF NOT EXISTS idx_tx_category ON ledger_transaction(category_id);
