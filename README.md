<img src="src/main/resources/static/image/cocomi-logo.png" alt="COCOmi Logo" width="84" />

# COCOmi

Java 17, Spring Boot 3.5, Spring Data JPA, MySQL 8.4로 만든 1인 커뮤니티 웹 서비스입니다.  
애플리케이션 개발부터 AWS EC2·Private RDS 무중단 배포, Cloudflare R2 미디어 직통 업로드, Resend 이메일 인증, 자동화 테스트(105개)까지 직접 구성했습니다.

- 브랜치 구성
  - `master`: 현재 운영 코드 (푸시 시 GitHub Actions 테스트·빌드·Blue-Green 배포)
  - `legacy/jsp`: 초기 JSP/JSTL 구현본 백업

---

## 기술 스택

<p>
  <img src="https://img.shields.io/badge/Java-17-ED8B00?style=flat-square&logo=openjdk&logoColor=white" alt="Java 17" />
  <img src="https://img.shields.io/badge/Spring_Boot-3.5.9-6DB33F?style=flat-square&logo=springboot&logoColor=white" alt="Spring Boot 3.5.9" />
  <img src="https://img.shields.io/badge/Spring_Security-6-6DB33F?style=flat-square&logo=springsecurity&logoColor=white" alt="Spring Security 6" />
  <img src="https://img.shields.io/badge/Spring_Data_JPA-Hibernate_6.6-59666C?style=flat-square&logo=hibernate&logoColor=white" alt="Spring Data JPA" />
  <img src="https://img.shields.io/badge/Thymeleaf-005F0F?style=flat-square&logo=thymeleaf&logoColor=white" alt="Thymeleaf" />
  <img src="https://img.shields.io/badge/MySQL-8.4_LTS-4479A1?style=flat-square&logo=mysql&logoColor=white" alt="MySQL 8.4 LTS" />
  <img src="https://img.shields.io/badge/AWS-EC2_%7C_RDS-232F3E?style=flat-square&labelColor=FF9900" alt="AWS EC2 RDS" />
  <img src="https://img.shields.io/badge/Docker-Blue--Green-2496ED?style=flat-square&logo=docker&logoColor=white" alt="Docker" />
  <img src="https://img.shields.io/badge/Nginx-HTTPS-009639?style=flat-square&logo=nginx&logoColor=white" alt="Nginx" />
  <img src="https://img.shields.io/badge/Cloudflare_R2-Presigned_URL-F38020?style=flat-square&logo=cloudflare&logoColor=white" alt="Cloudflare R2" />
  <img src="https://img.shields.io/badge/Resend-Email_API-111111?style=flat-square&logo=resend&logoColor=white" alt="Resend" />
  <img src="https://img.shields.io/badge/Kakao-OAuth_2.0-FEE500?style=flat-square&logo=kakao&logoColor=191919" alt="Kakao OAuth 2.0" />
  <img src="https://img.shields.io/badge/GitHub_Actions-CI%2FCD-2088FF?style=flat-square&logo=githubactions&logoColor=white" alt="GitHub Actions" />
  <img src="https://img.shields.io/badge/JUnit5_&_Mockito-98_Tests-25A162?style=flat-square&logo=junit5&logoColor=white" alt="98 Tests Passing" />
  <img src="https://img.shields.io/badge/Gradle-8.14-02303A?style=flat-square&logo=gradle&logoColor=white" alt="Gradle 8.14" />
  <img src="https://img.shields.io/badge/Ubuntu-Linux-E95420?style=flat-square&logo=ubuntu&logoColor=white" alt="Ubuntu" />
</p>

| 영역 | 사용 기술 |
| :--- | :--- |
| Backend | Java 17, Spring Boot 3.5.9, Spring MVC, Spring Data JPA (Hibernate 6.6), Spring Security 6, Spring Boot Actuator, RestClient, Jsoup 1.18 |
| Database | MySQL 8.4 LTS (AWS Private RDS, `utf8mb4`, `ddl-auto: validate`) |
| Storage / Mail / OAuth | Cloudflare R2 (AWS SDK v2 `2.29.52` Presigned URL), Resend HTTP API (DKIM/SPF/DMARC), Kakao OAuth 2.0 |
| View / Front | Thymeleaf, Bootstrap 4, Quill 2, JavaScript (AJAX) |
| Infra / CI·CD | AWS EC2 (Ubuntu, 2GB Swap), Docker (Non-root, GHCR), Host Nginx (Blue-Green), Certbot HTTPS, GitHub Actions |
| Test / Build | JUnit 5, Mockito, MockMvc (98개 테스트), Gradle 8.14 (`bootJar`) |

---

## 인프라 및 배포 구조

```txt
[GitHub Push (master)]
          │
          ▼
[GitHub Actions] (concurrency 직렬화 · README.md 변경 시 스킵)
  ├─ 1. Gradle 105개 단위/컨트롤러/보안 테스트 & bootJar 빌드
  ├─ 2. Docker Non-root 이미지 빌드 & GHCR 푸시
  └─ 3. SSH로 EC2 scripts/deploy.sh 실행 (종료 후 docker logout)
          │
          ▼
┌──────────────────── AWS EC2 (Ubuntu t3.micro + 2GB Swap) ────────────────────┐
│                                                                              │
│  [Browser HTTPS :443] ──► [Host Nginx + Certbot]                             │
│                                  │  service-url.inc (8081 ↔ 8082 무중단 전환)│
│                       ┌──────────┴──────────┐                                │
│                       ▼                     ▼                                │
│          [blog-blue :8081]     [blog-green :8082]                            │
│          (127.0.0.1 바인딩 · /actuator/health 확인 후 전환 · 실패 시 유지)   │
└──────────────┬─────────────────────────┬────────────────────────┬────────────┘
               │ SG 체이닝 (3306)        │ Presigned PUT URL      │ HTTPS 443
               ▼                         ▼                        ▼
   [Private AWS RDS MySQL 8.4]    [Cloudflare R2]          [Resend / Kakao]
```

- **무중단 배포와 롤백**: `scripts/deploy.sh`가 비활성 포트(8081/8082)에 새 컨테이너를 띄우고 `/actuator/health`를 최대 20회 확인합니다. 정상 응답이 왔을 때만 Nginx 설정을 바꿔 `reload`하며, 기동에 실패하면 기존 컨테이너를 유지한 채 `ERROR / Caused by:` 요약 로그를 출력합니다.
- **네트워크 격리**: 앱 컨테이너 포트를 `127.0.0.1`에만 바인딩해 외부 직접 접근을 막았고, RDS는 퍼블릭 접근을 닫고 EC2 보안 그룹만 허용했습니다.
- **리소스 관리**: `t3.micro`(1GB RAM) 환경에서 OOM을 막기 위해 2GB Swap을 붙였고, GIF(10MB)·영상(30MB)은 서버를 거치지 않고 브라우저가 Cloudflare R2 Presigned URL로 직접 PUT 하도록 분리했습니다.
- **운영 DB 검증**: 로컬(`application-local.yml`)은 `ddl-auto: update`, 운영(`application-prod.yml`)은 `ddl-auto: validate`로 분리해 테이블 변경 시 운영 RDS에 SQL을 먼저 검증·반영한 뒤 배포합니다.

---

## 주요 기능

### 게시판 · 미디어 · 검색
- **멀티 게시판과 공지 분리**: 관리자가 `/admin`에서 게시판을 생성·삭제할 수 있습니다. 공지사항(`adminOnly=true`)은 일반 사용자의 글쓰기·이동을 서버에서 `403`으로 차단하고 `알림` / `긴급 공지` 분류 및 새 공지 `NEW` 배지를 지원합니다.
- **Quill 2 에디터와 R2 업로드**: 일반 사진은 브라우저 Canvas에서 가로 1200px·JPEG 82%로 압축하며, GIF(최대 10MB)·MP4/WebM(최대 30MB)·WebP는 R2 Presigned URL(5분 만료)로 직접 업로드합니다. 확장자·MIME 화이트리스트로 SVG·HTML 업로드를 차단하고, 글 목록에 사진/GIF/영상 썸네일과 배지를 표시합니다.
- **통합·카테고리 검색**: 제목, 제목+내용, 닉네임 검색을 지원합니다. 닉네임 검색 시 카카오 회원의 `username`(이메일 포함 가능)은 매칭 대상에서 제외하고 탈퇴 회원은 null-safe로 처리합니다.
- **추천·조회수·댓글**: `BoardLike` 1인 1추천 토글과 카테고리별 인기글을 제공합니다. 조회수는 24시간 쿠키(`ViewCountGuard`)로 중복 증가를 막고, 댓글 입력창에서 `Enter`로 바로 작성(`Shift+Enter` 줄바꿈, 한글 조합 중 오작동 방지)할 수 있습니다.

### 알림 · 1:1 쪽지 (구름메시지)
- **알림(`Notification`)**: 내 글에 타인이 댓글을 달거나 추천이 처음 10개에 도달하면 헤더 알림종에 미읽음 배지가 뜹니다. 클릭, 전체 지우기, 해당 글 직접 열람 시 자동으로 읽음 처리됩니다.
- **1:1 쪽지(`Message`)**: 게시글 작성자 옆 쪽지 아이콘이나 헤더 메뉴(`/messages`)에서 상대방별 대화방(`/messages/thread/{peerId}`)을 열 수 있습니다. `afterId` 기반 2.5초 증분 폴링과 동시 송수신 커서 분리·`markThreadAsReadUpTo`로 대화와 읽음 표시(`lastReadSentId`)를 정확히 동기화하며, 백그라운드 탭에서는 폴링을 멈춥니다. 최대 500자 입력, 발신·수신 양측 독립 삭제, 탈퇴 시 `탈퇴한 유저` 보존을 지원합니다.

### 회원 · 인증 · 보안 · 관리자
- **회원가입 검증**: 아이디 실시간 중복확인(영문+숫자 조합), 비밀번호 8~60자 및 특수문자 필수·재확인, 자주 쓰는 도메인 선택형 이메일 입력, 필수 개인정보 수집 동의, 이메일 `UNIQUE` 제약(`uk_user_email`, 충돌 시 `409 Conflict`)을 적용했습니다.
- **Resend 이메일 인증과 계정 보호**: 가입 이메일 인증, 로그인 10회 연속 실패 시 계정 잠금, 이메일 인증 기반 비밀번호 재설정 및 잠금 해제(`/auth/resetPasswordForm`)를 제공합니다. 인증번호 오입력은 5회까지 제한합니다.
- **프로필 관리 분리**: 회원정보 조회(`/user/updateForm`), 닉네임 수정(`/user/editForm`, 6개월 쿨다운·초성/길이 제한·현재 비밀번호 확인), 비밀번호 변경(`/user/passwordForm`), 4단계 이메일 변경(`/user/emailForm`: 본인확인 → 기존 이메일 인증 → 새 이메일 입력 → 새 이메일 인증)을 분리했습니다.
- **카카오 로그인과 탈퇴 익명화**: 카카오 OAuth 2.0 로그인(인가 취소 복귀 처리, 익명 닉네임 자동 부여)과 탈퇴 시 Admin Key Unlink를 지원합니다. 탈퇴 시 알림·추천은 정리하고 게시글·댓글·쪽지는 `SET NULL`로 익명화합니다.
- **보안 방어**: Spring Security 6 CSRF 보호(`X-CSRF-TOKEN`·`POST /logout`)와 세션 쿠키 보안(`HttpOnly`·`SameSite=Lax`·운영 `Secure`)을 적용했습니다. 모든 수정·삭제 API에서 세션 사용자 소유권을 재검증(`403`)하고, 게시글 저장·수정 시 `HtmlSanitizer`(Jsoup)로 스크립트·이벤트 속성을 제거합니다. 로그인 상태에서 뒤로가기로 로그인·가입 화면이 캐시 노출되지 않도록 `no-store`와 `pageshow` 가드를 적용했습니다.

---

## 주요 트러블슈팅 및 설계 결정

1. **Linux RDS 테이블 대소문자 오류와 배포 실패 로그 확인**
   - 로컬 Windows MySQL(`lower_case_table_names=1`)에서는 통과하던 소문자 `reply` 네이티브 쿼리가 Linux RDS(`0`)에서 실패했습니다. 실제 엔티티 테이블명 `Reply`로 일치시키고, `deploy.sh` 기동 실패 시 `ERROR / Caused by:` 30줄을 먼저 추출하도록 바꿨습니다.
2. **Spring Security 6 세션 유실 및 HTML/API 예외 분리**
   - Security 6에서 `requireExplicitSave(true)`가 기본값이 되면서 카카오 로그인·회원수정 직후 리다이렉트 시 인증이 풀렸습니다. `HttpSessionSecurityContextRepository.saveContext()`로 명시 저장해 해결했습니다.
   - 삭제된 글로 뒤로가기 했을 때 `@RestController` 기반 전역 예외 핸들러가 원시 JSON을 출력하던 문제는 `BoardController`에 HTML 전용 `@ExceptionHandler`를 두고 삭제·탈퇴 직후 `location.replace("/")`를 적용해 분리했습니다.
3. **JPA N+1·반복 쿼리 개선과 이메일 오입력 횟수 롤백 문제**
   - `Board.replys`를 `FetchType.EAGER`에서 `LAZY`로 전환해 목록 조회 시 불필요한 전체 댓글 로딩을 제거하고, 추천·댓글 수 집계는 `IN :boardIds GROUP BY` 1회 배치 쿼리(20회 → 1회)로, 메인 카테고리별 최신글은 MySQL 8+ `ROW_NUMBER()` 1회 배치 쿼리(N회 → 1회)로 개선했습니다(로컬 MySQL `EXPLAIN`으로 커버링 인덱스 `Using index` 확인).
   - 이메일 인증번호 오입력 시 `IllegalArgumentException`으로 트랜잭션이 롤백되어 `attemptCount`가 저장되지 않던 문제는 검증 메서드에 `@Transactional(noRollbackFor = IllegalArgumentException.class)`를 적용해 해결했습니다.
4. **1:1 쪽지 동기화 방식 선택(SSE vs 2.5초 증분 폴링) 및 동시 송수신 커서 분리**
   - 현재 프로젝트는 `open-in-view: true` 설정을 쓰고 있어, SSE 장기 연결을 붙이면 요청이 유지되는 동안 HikariCP 커넥션(기본 10개)이 점유될 위험이 있습니다. Nginx 프록시 버퍼링 설정과 Blue-Green 무중단 전환 시 연결 끊김 부담까지 고려해 `afterId` 기반 2.5초 증분 폴링과 `document.hidden` 절전 방식을 선택했습니다.
   - 송수신이 동시에 겹칠 때 발신 응답이 폴링 커서(`lastId`)를 앞당겨 상대 메시지가 누락·선읽음되는 문제는 커서 전진을 `GET` 응답으로만 한정하고, 늦게 도착한 메시지는 ID 오름차순 삽입 + 서버 `markThreadAsReadUpTo` 상한 제한으로 해결했습니다.

---

## 데이터 모델 (8개 테이블)

| 테이블 | 역할 | 주요 제약 / 비고 |
| :--- | :--- | :--- |
| `User` | 회원 계정·프로필·잠금 상태 | `username`, `email`(`uk_user_email`), `nickname`(`uk_user_nickname`) `UNIQUE`, `failedLoginAttempts`, `accountLocked`, `nicknameUpdatedAt` |
| `Category` | 게시판 목록 | `name` `UNIQUE`, `adminOnly` 공지 권한 구분 |
| `Board` | 게시글·공지 본문 | `userId` `SET NULL`(탈퇴 익명화), `categoryId` `SET NULL`, `noticeType` |
| `Reply` | 게시글 댓글 | `userId` `SET NULL`, `boardId` 삭제 시 연쇄 제거 |
| `BoardLike` | 게시글 추천 | `UNIQUE (boardId, userId)` 1인 1추천 보장 |
| `Notification` | 댓글·추천 10+ 알림 | `isRead` 읽음 상태 관리 |
| `EmailVerification` | 이메일 인증번호 | `purpose` (`SIGNUP`, `RESET_PASSWORD`, `CURRENT_EMAIL`, `CHANGE_EMAIL`), 만료시간·오입력 횟수 |
| `Message` | 유저 간 1:1 쪽지 | `senderId`/`receiverId` `SET NULL`, `isRead`, `deletedBySender`/`deletedByReceiver` |

---

## 주요 API 엔드포인트

| 영역 | Method | Endpoint | 권한 | 설명 |
| :--- | :---: | :--- | :---: | :--- |
| 인증 | `GET` | `/api/auth/check-username` | 전체 | 아이디 형식 및 중복 실시간 확인 |
| 인증 | `POST` | `/api/auth/email/send`, `/verify` | 전체/회원 | 목적별 인증번호 발송(60초 재발송 제한) 및 검증 |
| 인증 | `POST` | `/api/auth/password/reset` | 전체 | 이메일 인증 기반 비밀번호 재설정 및 잠금 해제 |
| 회원 | `POST` | `/auth/joinProc` | 전체 | 회원가입 (이메일 인증·특수문자 비밀번호·동의 검증) |
| 회원 | `GET` | `/auth/kakao/callback` | 전체 | 카카오 OAuth 2.0 로그인 콜백 |
| 회원 | `PUT` | `/user`, `/user/password`, `/api/user/email` | 본인 | 닉네임(6개월 제한) · 비밀번호 · 4단계 이메일 변경 |
| 회원 | `DELETE` | `/user` | 본인 | 회원탈퇴 (카카오 Unlink · 글/댓글/쪽지 익명화) |
| 게시글 | `POST` / `PUT` / `DELETE` | `/api/board`, `/api/board/{id}` | 작성자/관리자 | 게시글 CRUD (Jsoup 살균 · 공지 권한 403 · 소유권 403) |
| 미디어 | `POST` | `/api/media/presign` | 회원 | Cloudflare R2 직통 업로드용 Presigned PUT URL 발급 |
| 추천·댓글 | `POST` / `DELETE` | `/api/board/{id}/like`, `/reply`, `/reply/{replyId}` | 회원/작성자 | 추천 토글(10+ 알림) · 댓글 작성/삭제 |
| 알림 | `GET` / `POST` | `/api/notifications`, `/{id}/read`, `/read-all` | 수신자 | 미읽음 알림 조회 및 읽음 처리 |
| 쪽지 | `GET` / `POST` / `DELETE` | `/api/messages/**` | 참여자 | 대화방 목록 · `afterId` 증분 조회 · 발송 · 개별/대화방 삭제 |
| 관리자 | `GET` / `POST` / `DELETE` | `/admin`, `/api/admin/**` | `ROLE_ADMIN` | 게시판 관리 · 강제탈퇴 · 게시글/댓글 관리 |
| 운영 | `GET` | `/actuator/health` | 전체 | Blue-Green 배포 헬스체크 |

---

## 프로젝트 구조

```txt
├── .github/workflows/deploy.yml       # 테스트 -> GHCR 이미지 -> EC2 Blue-Green 배포
├── Dockerfile / .dockerignore         # Eclipse Temurin 17 Non-root 이미지
├── scripts/deploy.sh                  # Nginx 8081 <-> 8082 전환, 헬스체크, 자동 롤백
└── src/
    ├── main/
    │   ├── java/com/example/my_blog/
    │   │   ├── config/                # SecurityConfig, auth(PrincipalDetail, LoginFailure/SuccessHandler)
    │   │   ├── controller/            # Board, User, Message, Admin View Controllers
    │   │   │   └── api/               # Board, User, EmailAuth, Media, Message, Notification, Admin API
    │   │   ├── dto/                   # 요청·응답 DTO (ResponseDto, UserJoin, Email, Media, Message 등)
    │   │   ├── handler/               # GlobalExceptionHandler (400/403/409/500 HTTP 상태코드 매핑)
    │   │   ├── model/                 # 8개 JPA 엔티티 + Kakao OAuth 모델
    │   │   ├── repository/            # 8개 Spring Data JPA Repository
    │   │   ├── service/               # Board, User, Admin, EmailVerification, ResendEmail, MediaStorage, Message
    │   │   └── util/                  # HtmlSanitizer (Jsoup), ViewCountGuard (24시간 쿠키)
    │   └── resources/
    │       ├── application.yml / application-prod.yml
    │       ├── static/                # css/style.css, js/(board,board-thumb,editor,message,notification,user).js
    │       └── templates/             # index, layout/, board/, user/, message/, admin/
    └── test/java/com/example/my_blog/ # 98개 자동화 테스트 (16개 테스트 클래스)
        ├── config/                    # BoardPublicRead, AdminAccess, EmailAuth, Message Security Tests (CSRF 포함)
        ├── controller/                # UserControllerKakaoCancelTest
        └── service/                   # BoardServiceAuth, BoardLatestByCategory, BoardListDateFormat,
                                       # UserNicknameAndUpdate, UserServiceWithdraw, AdminService,
                                       # EmailVerification, LoginLockAndReset, MediaStorage, MessageService,
                                       # HtmlSanitizer, ViewCountGuard
```

---

## 로컬 실행 및 테스트

### 1. 로컬 설정 파일 생성
`src/main/resources/application-local.yml`은 `.gitignore`에 포함되어 있어 직접 만들어야 합니다. `r2`와 `resend` 항목은 비워둬도 서버 기동에는 문제가 없습니다.

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/blog?serverTimezone=Asia/Seoul&createDatabaseIfNotExist=true
    username: <DB_USERNAME>
    password: <DB_PASSWORD>
  jpa:
    hibernate:
      ddl-auto: update

cos:
  key: <OAUTH_INTERNAL_KEY>

kakao:
  client-id: <KAKAO_REST_API_KEY>
  redirect-uri: http://localhost:8000/auth/kakao/callback
  admin-key: <KAKAO_ADMIN_KEY>

# 선택: R2 미디어 업로드 테스트 시 입력
r2:
  endpoint: <R2_ENDPOINT>
  access-key: <R2_ACCESS_KEY>
  secret-key: <R2_SECRET_KEY>
  bucket: cocomi-media
  public-url: <R2_PUBLIC_URL>

# 선택: Resend 이메일 발송 테스트 시 입력
resend:
  api-key: <RESEND_API_KEY>
  from: COCOmi <noreply@cocomi.cloud>
```

### 2. 테스트 및 서버 실행

```bash
# CI와 동일한 98개 단위·컨트롤러·보안 테스트 실행
./gradlew test --tests "com.example.my_blog.service.*" --tests "com.example.my_blog.controller.*" --tests "com.example.my_blog.config.*"

# 로컬 서버 실행 (기본 프로파일: local, 포트: 8000)
./gradlew bootRun
```
