# Auto Ledger (개인용 자동 가계부)

Spring Boot 4.1.2 (Java 25, Gradle 9.8.2, Spring Data JPA) 백엔드와 React (TypeScript, Vite, Tailwind CSS) 프론트엔드로 구성된 로컬 구동형 개인 가계부 프로젝트입니다.

---

## 주요 기능

1. **데이터 수집 파이프라인 (`LedgerIngestService` & `MailSyncService`)**
   - **엑셀/ZIP 직접 업로드 (`POST /api/ledger/upload`)**
     - 암호가 걸린 `.zip`(뱅크샐러드 내보내기 등, `zip4j`) 및 암호/일반 `.xlsx`/`.xls`(`Apache POI`) 파일을 자동으로 복호화하고 파싱합니다.
     - ZIP 내 한글 파일명 인코딩(`UTF-8` 및 `CP949/MS949`)을 모두 지원하며, 엑셀 상단 20행 이내에서 헤더(`날짜/일자`, `시간`, `타입/구분`, `내용/가맹점/적요`, `금액/출금/입금`, `결제수단`)를 자동 감지하여 뱅크샐러드 및 각 은행/카드사 포맷을 모두 처리합니다.
   - **이메일(IMAP) 자동/수동 수집 (`POST /api/ledger/sync-mail` & `StartupMailSyncRunner`)**
     - 로컬 서버 기동 시(`ApplicationRunner`) 또는 화면의 `[📩 메일함 동기화]` 버튼 클릭 시 IMAP(`imaps`, SSL 993 포트)으로 메일함에 접속해 거래내역 메일(`뱅크샐러드`, `거래내역`, `토스`, `가계부`, `명세서`, `내보내기`)의 중첩 MIME 첨부파일까지 재귀 탐색하여 추출합니다.
     - 안 읽은(`UNSEEN`) 대상 메일이 없을 경우 최근 메일 30통을 재확인하여 누락된 첨부파일을 복구하며, 이미 반영된 내역은 해시 기반으로 자동 중복 제외됩니다.

2. **중복 방지 및 키워드 기반 자동 분류 (`TransactionCommandService`)**
   - **Idempotency 보장**: `거래일시 + 금액 + 가맹점명 + 결제수단` 조합의 SHA-256 고유 해시(`dedup_hash` UNIQUE)를 통해 동일하거나 기간이 겹치는 엑셀을 여러 번 업로드해도 중복 저장되지 않습니다.
   - **자동 분류 룰 엔진 (`CategoryRule`)**: 가맹점명에 특정 키워드(예: `스타벅스`, `코레일`)가 포함되면 우선순위에 따라 자동으로 카테고리를 매핑합니다.
   - **원클릭 빠른 분류 & 일괄 업데이트**: 미분류 내역에서 카테고리를 클릭하면 즉시 반영되며, `자동 분류 키워드 등록` 체크 시 동일 키워드를 포함하는 기존 미분류 내역까지 한 번에 일괄 분류됩니다.

3. **로컬 파일 DB 기본 내장 (H2 Embedded File Mode)**
   - 별도 DB 서버를 설치하거나 구동하지 않아도 `~/ledger-db/ledger_data.mv.db` 로컬 파일에 데이터가 영구 보존됩니다. (추후 MariaDB/MySQL 등으로 즉시 전환 가능)

---

## 프로젝트 구조

```text
auto-ledger/
├── .vscode/
│   └── settings.json         # IDE Java 25 런타임 및 Gradle 연동 설정
├── backend/                  # Spring Boot 4.1.2 + Java 25 (Gradle 9.8.2)
│   ├── src/main/java/com/autoledger/
│   │   ├── config/           # CORS 설정 (WebConfig)
│   │   ├── controller/       # 가계부 API (LedgerImportController) & 헬스체크
│   │   ├── dto/              # 요청/응답 DTO
│   │   ├── entity/           # Category, CategoryRule, LedgerTransaction
│   │   ├── repository/       # Spring Data JPA Repositories
│   │   ├── runner/           # 초기 데이터 시딩 및 기동 시 이메일 수집 (StartupMailSyncRunner)
│   │   └── service/          # LedgerIngestService, MailSyncService, TransactionCommandService
│   ├── src/main/resources/
│   │   ├── application.yml        # 공통 설정 (Git 추적 대상, 민감정보 미포함)
│   │   ├── application-secret.yml # 로컬 전용 민감정보 설정 (.gitignore 제외 대상)
│   │   └── schema-reference.sql   # DDL 스키마 레퍼런스
│   ├── build.gradle
│   └── gradle.properties     # 로컬 JDK 25 경로 지정
└── frontend/                 # React 18 + TypeScript + Vite + Tailwind CSS
    ├── src/
    │   └── App.tsx           # 가계부 대시보드 (요약 카드, 원클릭 미분류 정리, 수동 입력, 지출 비중)
    ├── package.json
    └── vite.config.ts        # /api -> http://localhost:8080 프록시 설정
```

---

## 민감 정보 및 이메일(IMAP) 설정 방법

개인 비밀번호나 이메일 계정 정보가 Git에 노출되지 않도록 **`application-secret.yml` 분리 방식**을 사용합니다.  
`application-secret.yml`은 `.gitignore`에 등록되어 있어 Git에 커밋되지 않으며, `application.yml`의 `spring.config.import: optional:classpath:application-secret.yml` 설정을 통해 실행 시 자동으로 로드됩니다.

### 1. `backend/src/main/resources/application-secret.yml` 작성

클론 후 최초 1회 아래 경로에 파일을 생성(또는 수정)합니다.

```yaml
# backend/src/main/resources/application-secret.yml
ledger:
  file:
    password: "엑셀_또는_ZIP_압축해제_비밀번호"
  mail:
    enabled: false # 서버 기동 시 자동 메일 동기화를 원하면 true로 변경
    imap-host: imap.naver.com
    imap-port: 993
    username: "네이버아이디"
    password: "네이버_12자리_애플리케이션_비밀번호"
```

### 2. 네이버 메일 IMAP 및 2단계 인증 설정 체크리스트

1. **IMAP/SMTP 사용 켜기**:
   - PC 네이버 메일 좌측 하단 **[환경설정]** → **[POP3/IMAP 설정]** → 두 번째 탭 **[IMAP/SMTP 설정]** → **IMAP/SMTP 사용**을 **`[사용함]`**으로 선택 후 **[확인]** 클릭
2. **애플리케이션 비밀번호 발급 (2단계 인증 사용 시 필수)**:
   - 네이버 **[내정보]** → **[보안설정]** → **[2단계 인증 (관리)]** → 하단 **[애플리케이션 비밀번호 관리]**에서 생성한 **12자리 비밀번호**를 `application-secret.yml`의 `ledger.mail.password`에 입력 (일반 로그인 비밀번호는 사용 불가)

---

## 실행 방법

### 1. Backend 실행 (포트: `8080`)

```powershell
cd backend
.\gradlew.bat bootRun
```

- H2 DB 콘솔: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:file:~/ledger-db/ledger_data;AUTO_SERVER=TRUE;MODE=MySQL`)
- 헬스체크 API: `http://localhost:8080/api/health`

### 2. Frontend 실행 (포트: `5173`)

```powershell
cd frontend
npm run dev
```

- 대시보드 접속: `http://localhost:5173`
