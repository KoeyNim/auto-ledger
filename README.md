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

4. **기동 시 초기화 작업 분리 및 ON/OFF 제어 (`runner`)**
   - `DefaultCategoryInitializer` (`@Order(1)`): DB가 비어 있을 때 기본 카테고리 및 자동 분류 규칙 생성 (`ledger.init.default-categories-enabled`)
   - `MockDataInitializer` (`@Order(2)`): 개발/테스트용 Mock 거래 내역 생성 (`ledger.mock.enabled=true` 또는 `dev` 프로필일 때만 실행)
   - `StartupMailSyncRunner` (`@Order(3)`): 기동 시 IMAP 메일함 자동 수집 (`ledger.mail.enabled=true`일 때만 실행)

5. **가계부 대시보드 UI (`frontend`)**
   - 초기 진입 시 현재 연·월 기준 자동 조회 및 수동 입력 폼 오늘 날짜 자동 세팅
   - 거래 내역 필터(`전체`/`미분류`/`지출`/`수입`), 가맹점명 검색, 클라이언트 페이징(`10`/`20`/`50건씩` 선택 및 페이지 이동 바) 지원
   - 월별 요약 카드(수입·지출·순저축·미분류), 항목별 지출 비중 바, 현금/이체 수동 단건 등록 폼 제공

---

## 프로젝트 구조

```text
auto-ledger/
├── .vscode/
│   └── settings.json         # IDE Java 25 런타임 및 Gradle 연동 설정
├── scripts/
│   └── dev.mjs               # 백엔드·프론트엔드 로컬 동시 구동 및 깔끔한 종료 스크립트 (외부 의존성 없음)
├── package.json              # 루트 동시 구동 스크립트 (npm run dev / dev:mock)
├── backend/                  # Spring Boot 4.1.2 + Java 25 (Gradle 9.8.2)
│   ├── src/main/java/com/autoledger/
│   │   ├── config/           # CORS 설정 (WebConfig)
│   │   ├── controller/       # 가계부 API (LedgerImportController) & 헬스체크
│   │   ├── dto/              # 요청/응답 DTO
│   │   ├── entity/           # Category, CategoryRule, LedgerTransaction
│   │   ├── enums/            # TxType, SourceType, CategoryColor, DefaultCategory
│   │   ├── repository/       # Spring Data JPA Repositories
│   │   ├── runner/           # DefaultCategoryInitializer, MockDataInitializer, StartupMailSyncRunner
│   │   └── service/          # LedgerIngestService, MailSyncService, TransactionCommandService
│   ├── src/main/resources/
│   │   ├── application.yml        # 공통 설정 (Git 추적 대상, 민감정보 미포함)
│   │   ├── application-dev.yml    # 개발/테스트 프로필 (Mock 데이터 ON, SQL 로그 ON)
│   │   ├── application-prod.yml   # 실사용/운영 프로필 (Mock 데이터 OFF, H2 콘솔 OFF)
│   │   ├── application-secret.yml # 로컬 전용 민감정보 설정 (.gitignore 제외 대상)
│   │   └── schema-reference.sql   # DDL 스키마 레퍼런스
│   ├── build.gradle
│   └── gradle.properties.example # 로컬 JDK 25 경로 설정 예시 (실제 gradle.properties는 Git 제외)
└── frontend/                 # React 18 + TypeScript + Vite + Tailwind CSS
    ├── src/
    │   ├── types/ledger.ts   # TxType, SourceType, CategoryColor, DefaultCategoryName 상수 및 타입
    │   └── App.tsx           # 가계부 대시보드 (현재 월 자동 조회, 페이징, 요약 카드, 원클릭 미분류 정리, 수동 입력, 지출 비중)
    ├── package.json
    └── vite.config.ts        # /api -> http://127.0.0.1:8080 프록시 설정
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

### 3. 주요 설정 프로퍼티 정리 (`application.yml` / 환경 변수)

| 프로퍼티 | 환경 변수 | 기본값 | 설명 |
| :--- | :--- | :---: | :--- |
| `ledger.cors.allowed-origins` | `LEDGER_CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | CORS 허용 프론트엔드 도메인 (쉼표로 복수 지정 가능) |
| `ledger.init.default-categories-enabled` | `LEDGER_DEFAULT_CATEGORIES_ENABLED` | `true` | 최초 기동 시 기본 카테고리·자동분류 룰 생성 여부 |
| `ledger.mock.enabled` | `LEDGER_MOCK_ENABLED` | `false` | 개발/테스트용 Mock 거래 내역 생성 여부 (`dev` 프로필에서 `true`) |
| `ledger.file.password` | `LEDGER_FILE_PASSWORD` | *(빈 값)* | 암호 걸린 엑셀/ZIP 파일 해제 비밀번호 |
| `ledger.mail.enabled` | `LEDGER_MAIL_ENABLED` | `false` | 서버 기동 시 IMAP 메일함 자동 수집 여부 |
| `ledger.mail.imap-host` | `LEDGER_MAIL_HOST` | `imap.naver.com` | IMAP 메일 서버 호스트 |
| `ledger.mail.imap-port` | `LEDGER_MAIL_PORT` | `993` | IMAP SSL 포트 |
| `ledger.mail.username` | `LEDGER_MAIL_USERNAME` | *(빈 값)* | 이메일 아이디 |
| `ledger.mail.password` | `LEDGER_MAIL_PASSWORD` | *(빈 값)* | 이메일 애플리케이션 비밀번호 |

---

## 로컬 구동 방법

루트 디렉토리에서 `npm run dev` 한 줄로 **백엔드(`8080`)와 프론트엔드(`5173`)를 동시에 실행**할 수 있습니다.

### 1. 사전 요구 사항
- **Java**: JDK 25 (시스템 `JAVA_HOME`이 JDK 25가 아니라면 `backend/gradle.properties.example`을 `backend/gradle.properties`로 복사해 경로를 지정하세요.)
- **Node.js**: v18 이상 (npm 포함)

### 2. 최초 1회 준비 (클론 직후)
1. **프론트엔드 의존성 설치**:
   ```powershell
   npm run install:all
   ```
2. **로컬 비밀번호/메일 설정** *(엑셀 암호 해제 및 이메일 동기화 사용 시)*:
   - 위 안내에 따라 `backend/src/main/resources/application-secret.yml` 파일을 작성합니다.

### 3. 한 번에 동시 실행 (추천)

프로젝트 루트(`auto-ledger/`)에서 아래 명령어 중 하나를 실행합니다. 하나의 터미널에 `[BACK]`, `[FRONT]` 로그가 색상으로 구분되어 출력되며, `Ctrl + C` 한 번으로 둘 다 종료됩니다.

```powershell
# 기본 / 실사용 모드 (Mock 데이터 OFF)
npm run dev

# 개발 / 테스트 모드 (dev 프로필, Mock 데이터 ON + SQL 로그 ON)
npm run dev:mock

# 운영 / 실사용 프로필 (prod 프로필, Mock 데이터 OFF + H2 콘솔 OFF)
npm run dev:prod
```

<details>
<summary>개별 터미널로 따로 실행하고 싶은 경우</summary>

* **터미널 1 — Backend 실행 (포트: `8080`)**:
  ```powershell
  npm run backend        # 또는 cd backend && .\gradlew.bat bootRun
  npm run backend:mock   # dev 프로필 (Mock 데이터 ON)
  ```
* **터미널 2 — Frontend 실행 (포트: `5173`)**:
  ```powershell
  npm run frontend       # 또는 cd frontend && npm run dev
  ```

</details>

### 4. 접속 및 연동 확인
- **가계부 대시보드**: `http://localhost:5173`
  - 진입 시 현재 연·월 기준으로 자동 조회됩니다.
  - 상단에 **`● DB 연동됨`** 배지가 표시되면 백엔드와 정상 연동된 상태입니다. (`○ 로컬 미리보기 모드`로 보이면 백엔드 실행 상태를 확인하세요.)
- **백엔드 헬스체크 API**: `http://localhost:8080/api/health`
- **H2 DB 웹 콘솔**: `http://localhost:8080/h2-console`
  - JDBC URL: `jdbc:h2:file:~/ledger-db/ledger_data;AUTO_SERVER=TRUE;MODE=MySQL`
  - User Name: `sa` / Password: *(비워둠)*

### 5. 종료 방법
- 실행 중인 각 터미널에서 `Ctrl + C`로 종료합니다.
- 거래 내역과 자동 분류 규칙은 로컬 H2 파일(`~/ledger-db/ledger_data.mv.db`)에 영구 저장되므로 다음 구동 시 그대로 유지됩니다.

### 6. 트러블슈팅
- **`[vite] http proxy error ... ECONNREFUSED 127.0.0.1:8080`**
  - 백엔드(`8080` 포트)가 꺼져 있거나 아직 기동 중일 때 발생합니다. 터미널 1에서 `.\gradlew.bat bootRun` 실행이 완료된 뒤 브라우저를 새로고침하세요.
- **Gradle 실행 시 Java 버전 오류**
  - `backend/gradle.properties`의 `org.gradle.java.home` 경로를 본인 PC의 JDK 25 경로로 수정하세요.
- **이메일 동기화 인증 오류 (`AuthenticationFailedException`)**
  - 네이버 메일 `IMAP/SMTP 사용함` 설정 여부와 12자리 애플리케이션 비밀번호를 확인한 뒤 백엔드 서버를 재시작하세요.
