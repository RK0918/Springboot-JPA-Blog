<p align="center">
  <img src="src/main/resources/static/image/cocomi-logo.png" alt="COCOmi Logo" width="110" />
</p>

<h1 align="center">COCOmi — Spring Boot JPA Community Platform</h1>

<p align="center">
  Spring Boot 3.5 · Spring Data JPA · Spring Security 6 · AWS EC2/RDS · Docker Blue-Green CI/CD로<br />
  설계부터 보안 고도화·실서비스 무중단 운영까지 직접 구축한 커뮤니티 플랫폼입니다.
</p>

<p align="center">
  <a href="https://cocomi.cloud"><b>🌐 Live Service: https://cocomi.cloud</b></a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Java-17-ED8B00?style=flat-square&logo=openjdk&logoColor=white" alt="Java 17" />
  <img src="https://img.shields.io/badge/Spring_Boot-3.5.9-6DB33F?style=flat-square&logo=springboot&logoColor=white" alt="Spring Boot 3.5.9" />
  <img src="https://img.shields.io/badge/Spring_Security-6-6DB33F?style=flat-square&logo=springsecurity&logoColor=white" alt="Spring Security 6" />
  <img src="https://img.shields.io/badge/Spring_Data_JPA-Hibernate_6.6-59666C?style=flat-square&logo=hibernate&logoColor=white" alt="Spring Data JPA" />
  <img src="https://img.shields.io/badge/Thymeleaf-005F0F?style=flat-square&logo=thymeleaf&logoColor=white" alt="Thymeleaf" />
  <img src="https://img.shields.io/badge/MySQL-8.4_LTS-4479A1?style=flat-square&logo=mysql&logoColor=white" alt="MySQL 8.4 LTS" />
  <img src="https://img.shields.io/badge/Docker-Blue--Green-2496ED?style=flat-square&logo=docker&logoColor=white" alt="Docker" />
  <img src="https://img.shields.io/badge/GitHub_Actions-CI%2FCD-2088FF?style=flat-square&logo=githubactions&logoColor=white" alt="GitHub Actions" />
  <img src="https://img.shields.io/badge/AWS-EC2_%7C_RDS-FF9900?style=flat-square&logo=amazonaws&logoColor=white" alt="AWS" />
  <img src="https://img.shields.io/badge/JUnit5_&_Mockito-46_Tests_Passing-25A162?style=flat-square&logo=junit5&logoColor=white" alt="46 Tests Passing" />
</p>

---

## 1. 프로젝트 소개

- **서비스 주소**: [https://cocomi.cloud](https://cocomi.cloud) (HTTPS 자동 갱신 · 실서비스 운영 중)
- **개발 형태**: 1인 풀스택 설계 · 백엔드 보안 고도화 · AWS 클라우드 & 무중단 CI/CD 구축
- **핵심 지향점**: 단순 CRUD 구현에서 멈추지 않고 **서버 신뢰 경계 보안(IDOR · RBAC · OAuth 스푸핑 방어), 무중단 스키마 마이그레이션(`ddl-auto: validate`), N+1 쿼리 제거, 실서비스 장애 트러블슈팅 및 46개 자동화 테스트**까지 실무 기준으로 고도화했습니다.
- **브랜치 전략**:
  - `master`: 실서비스 운영 브랜치 (`v1.8` · 푸시 시 GitHub Actions 테스트·빌드·Blue-Green 자동 무중단 배포)
  - `legacy/jsp`: 초기 JSP/JSTL 학습 원본 보존

---

## 2. 기술 스택

| 구분 | 기술 |
| :--- | :--- |
| **Language** | Java 17 (LTS), JavaScript (ES6) |
| **Backend** | Spring Boot 3.5.9, Spring MVC, Spring Data JPA (Hibernate 6.6), Spring Boot Actuator, `RestClient` |
| **Security & Auth** | Spring Security 6 (`Lambda DSL`, `@EnableMethodSecurity`), BCrypt, Kakao OAuth 2.0 (Login & Admin Key Unlink) |
| **Database** | AWS RDS MySQL 8.4 LTS (`utf8mb4`, Private Subnet / Security Group Chaining, `ddl-auto: validate`) |
| **View & Editor** | Thymeleaf, Spring Security 6 Extras, Bootstrap 4, **Quill 2** (클라이언트 Canvas 이미지 자동 압축), jQuery / AJAX |
| **Test & Build** | JUnit 5, Mockito, AssertJ, MockMvc (`@WebMvcTest`), Gradle 8.14 (`bootJar`) — **46 Tests Passing** |
| **Infra & CI/CD** | Docker (Non-root, Layered JAR), GitHub Actions, GHCR, AWS EC2 (Ubuntu + 2GB Swap), Host Nginx Blue-Green, Let's Encrypt Certbot |

---

## 3. 운영 클라우드 & 무중단 CI/CD 아키텍처

```txt
[Developer Push (master)]
          │
          ▼
[GitHub Actions CI/CD] (concurrency 직렬화 · README.md paths-ignore)
  ├─ 1. Gradle 46개 단위/컨트롤러/보안 테스트 & bootJar 빌드
  ├─ 2. Docker 이미지 빌드 & GHCR(ghcr.io) 푸시
  └─ 3. SSH로 EC2 scripts/deploy.sh 실행 (배포 후 docker logout)
          │
          ▼
┌─────────────────── AWS EC2 (Ubuntu t3.micro + 2GB Swap) ───────────────────┐
│                                                                            │
│   [Client HTTPS :443] ──► [Host Nginx + Certbot Auto-SSL]                  │
│                                  │  include service-url.inc (무중단 스왑)  │
│                       ┌──────────┴──────────┐                              │
│                       ▼                     ▼                              │
│          [Docker: blog-blue]    [Docker: blog-green]                       │
│          127.0.0.1:8081->8000   127.0.0.1:8082->8000                       │
│          (/actuator/health OK → Nginx reload → 이전 컨테이너 안전 종료)    │
└───────────────────────────────────────┬────────────────────────────────────┘
                                        │ Security Group Chaining (3306, Private)
                                        ▼
                       [AWS RDS MySQL 8.4 LTS (Private)]
                   User · Category · Board · Reply · BoardLike · Notification
```

---

## 4. 주요 기능

### 커뮤니티 & 멀티 게시판
- **3단계 탐색 구조**: 메인(`/`, 카테고리별 최신 5건 미리보기 + 추천 10+ 랜덤 3선) · 게시판 디렉토리(`/boards`, 5열 산세리프) · 전용 카테고리(`/board/category/{id}`, 20건/페이지)
- **공지사항 UX**: 관리자 전용(`adminOnly=true`) 작성/이동 서버 `403` 보호 · 목록 썸네일 숨김 · 브라우저 `localStorage` 기반 새 공지 `NEW` 배지(클릭 시 해제)
- **게시글 추천 & 인기글**: `BoardLike` 토글 API(`UNIQUE (boardId, userId)`), N+1 방지 배치 집계, 카테고리별 **오늘의 인기글**(`/board/category/{id}/popular`)
- **카테고리 검색 & 상단 통합검색(`/board/search`)**: `제목` · `제목+내용` · `닉네임` 3종 검색 지원 (카카오 회원 `username`/이메일 비매칭 개인정보 보호 + 탈퇴 유저 null-safe)
- **Quill 2 에디터**: 작성/수정 화면 전용 로드, 사진 첨부·클립보드 붙여넣기 시 최대 가로 `1200px` · JPEG 82% 자동 압축(GIF 움짤은 5MB 이내 원본 보존)

### 알림 & 관리자 대시보드
- **구름 알림종(`Notification`)**: 내 게시글 댓글 등록(`REPLY`) 및 추천 10개 최초 돌파(`POPULAR_10`, 중복 스팸 방지) 시 헤더 구름 종에 미읽음 배지 노출 · 클릭/모두 지우기/글 직접 열람 3가지 자동 읽음 처리
- **관리자 대시보드(`/admin`)**: URL(`hasRole("ADMIN")`) + `@PreAuthorize` 2중 보호 · 4칸 요약 카드 · 커스텀 카테고리 생성/삭제(`공지사항` 보호 · 소속 글 `SET NULL` 보존) · 회원 강제탈퇴(본인 계정 삭제 차단 · 카카오 Unlink 연동) · 게시글/댓글 관리

### 회원 · 인증 · 개인정보 보호
- **이중 입력 검증**: 일반 회원가입 ID 영문+숫자 필수 조합(`^(?=.*[A-Za-z])(?=.*\d)[A-Za-z\d]{4,}$`, 한글/특수문자 차단) · 비밀번호 8자 이상 · 이메일 선택 검증 · 닉네임 중복 방지(앱 + DB `UNIQUE KEY`)
- **카카오 OAuth 2.0**: 인가 코드 취소(`error=access_denied`) 안전 복귀 · 실명 대신 익명 닉네임(`코코미_XXXX`) 자동 부여 · `RestClient` 기반 Admin Key Unlink
- **회원탈퇴 익명화**: 일반 회원 비밀번호 검증 / 카카오 Unlink 후 알림·추천 정리, 게시글·댓글은 `SET NULL` 익명화(`탈퇴한 유저`) + 세션 즉시 무효화

---

## 5. 핵심 엔지니어링 & 트러블슈팅 하이라이트

<details>
<summary><b>1) Blue-Green 무중단 배포 & 운영 RDS <code>ddl-auto: validate</code> 무중단 마이그레이션</b></summary>

- **구조**: Host Nginx `service-url.inc`로 Blue(`8081`) ↔ Green(`8082`) 포트를 무중단 전환하고, 신규 컨테이너 `/actuator/health` 실패 시 기존 컨테이너를 유지한 채 자동 롤백합니다.
- **DB 안전성**: 운영 RDS는 `ddl-auto: validate`로 잠그고, `Category` · `BoardLike` · `Notification` 추가 시 선(先) DDL 마이그레이션 → 앱 배포 순서를 준수했습니다. Hibernate 6.6 + MySQL 8.4 환경에서 Java `boolean`이 `TINYINT(1)`이 아닌 `BIT(1)`로 검증되는 함정을 사전 반영했습니다.

</details>

<details>
<summary><b>2) Windows vs Linux MySQL 대소문자(<code>lower_case_table_names</code>) 장애 해결</b></summary>

- **문제**: 로컬 Windows MySQL(`lower_case_table_names=1`)에서는 정상 동작하던 댓글 네이티브 쿼리(`INSERT INTO reply ...`)가 운영 Linux RDS(`lower_case_table_names=0`)에서 `Table 'cocomi.reply' doesn't exist` 오류를 발생시켰습니다.
- **해결**: `PhysicalNamingStrategyStandardImpl` 기준 실제 테이블명(`Reply`)과 정확히 일치하도록 수정하고, 이후 모든 JPQL/DDL에서 대소문자를 엄격히 통일했습니다.

</details>

<details>
<summary><b>3) 추천수 N+1 방지 배치 집계 & MySQL 8.4 <code>ONLY_FULL_GROUP_BY</code> 회피</b></summary>

- **N+1 해결**: 목록 20건 출력 시 게시글마다 `COUNT`를 날리지 않고 `GROUP BY bl.board.id` 1회 배치 쿼리(`countGroupByBoardIds`)로 `Map<Integer, Long>` 집계.
- **인기글 정렬**: MySQL 8.4 기본 `ONLY_FULL_GROUP_BY`와 `@Lob` 컬럼 충돌을 막기 위해 `GROUP BY b` 대신 상관 서브쿼리 + 정렬 없는 `PageRequest`를 사용해 추천수 내림차순을 안정적으로 보장했습니다.

</details>

<details>
<summary><b>4) 서버 신뢰 경계 보안: IDOR <code>403</code> · OAuth 스푸핑 차단 · 닉네임 검색 프라이버시</b></summary>

- 모든 수정·삭제 API는 클라이언트 입력 ID 대신 `@AuthenticationPrincipal` 세션 ID로 소유자를 검증(`403 Forbidden`).
- 일반 회원가입 API(`POST /auth/joinProc`)에서 `user.setOauth(null)`을 강제 고정해 소셜 예외 규칙 우회를 차단하고, 닉네임 검색 쿼리에서도 카카오 회원의 `username`(이메일 포함 가능)이 절대 매칭되지 않도록 방어했습니다.

</details>

<details>
<summary><b>5) 삭제된 글 뒤로가기 시 원시 JSON 노출 버그 해결 (<code>@ExceptionHandler</code> 우선순위)</b></summary>

- **문제**: 삭제된 게시글 URL(`/board/{id}`)로 브라우저 뒤로가기 시 `@ControllerAdvice + @RestController`인 `GlobalExceptionHandler`가 HTML 페이지 예외까지 가로채 원시 JSON을 브라우저에 그대로 출력.
- **해결**: HTML 뷰 컨트롤러(`BoardController`)에 전용 `@ExceptionHandler(IllegalArgumentException.class)`를 두어 기존 JSON API 응답은 건드리지 않고 깔끔한 404 안내 화면(`board/notFound.html`)을 렌더링하며, 글 삭제·회원 탈퇴 시 `location.replace("/")`로 삭제 URL이 히스토리에 남지 않도록 이중 방어했습니다.

</details>

<details>
<summary><b>6) iOS Safari 다크모드 SVG 반전 해결 & Summernote → Quill 2 전환</b></summary>

- iOS Safari 강제 다크모드에서 `<img src="...svg">` 로고가 검게 반전되는 문제를 투명 래스터 PNG(`TopLeftAlpha=0`)로 해결했습니다.
- 전역 로드되던 Summernote를 제거하고 작성/수정 화면에서만 Quill 2를 로드하며, Canvas 자동 리사이즈(`1200px`, JPEG 82%)로 모바일 대용량 이미지 DB 부하를 대폭 줄였습니다.

</details>

---

## 6. 주요 API 명세

| 영역 | Method | Endpoint | 인증 / 권한 | 설명 |
| :--- | :---: | :--- | :---: | :--- |
| **회원** | `POST` | `/auth/joinProc` | X | 일반 회원가입 (영문+숫자 ID · PW 8자 · 닉네임 중복 검증) |
| **회원** | `GET` | `/auth/kakao/callback` | X | 카카오 OAuth 2.0 콜백 (취소 시 로그인 화면 안전 복귀) |
| **회원** | `PUT` | `/user` | O (본인) | 닉네임·이메일 수정 및 Security 6 세션 즉시 동기화 |
| **회원** | `PUT` | `/user/password` | O (일반회원) | 현재 비밀번호 검증 후 비밀번호 전용 변경 (소셜 차단) |
| **회원** | `DELETE` | `/user` | O (본인) | 회원탈퇴 (Kakao Unlink · 알림/추천 삭제 · 글/댓글 익명화) |
| **게시글** | `GET` | `/boards`, `/board/search` | X | 게시판 디렉토리 및 전체 통합검색 (`제목`/`제목+내용`/`닉네임`) |
| **게시글** | `GET` | `/board/category/{id}`, `/popular` | X | 카테고리 목록(검색 포함) 및 오늘의 인기글 |
| **게시글** | `POST` / `PUT` / `DELETE` | `/api/board`, `/api/board/{id}` | O (작성자/권한) | 게시글 CRUD (공지사항 일반유저 `403`, 타인 수정/삭제 `403`) |
| **추천** | `POST` | `/api/board/{id}/like` | O | 게시글 추천 토글 & 추천 10개 최초 돌파 알림 트리거 |
| **댓글** | `POST` / `DELETE` | `/api/board/{id}/reply`, `/{replyId}` | O (작성자) | 댓글 작성(타인 글 알림 생성) / 삭제 |
| **알림** | `GET` / `POST` | `/api/notifications`, `/{id}/read`, `/read-all` | O (수신자) | 미읽음 알림 목록 조회 · 단건/전체 읽음 처리 |
| **관리자** | `GET` / `POST` / `DELETE` | `/admin`, `/api/admin/**` | `ROLE_ADMIN` | 카테고리 생성/삭제 · 유저 강제탈퇴 · 글/댓글 관리 |
| **운영** | `GET` | `/actuator/health` | X | Nginx Blue-Green 무중단 배포 헬스체크 |

---

## 7. 프로젝트 구조

```txt
├── .github/workflows/deploy.yml       # GitHub Actions CI/CD (테스트 → GHCR → EC2 Blue-Green)
├── Dockerfile / .dockerignore         # Eclipse Temurin 17 Non-root 이미지 & BuildKit 화이트리스트
├── scripts/deploy.sh                  # Host Nginx Blue(8081)↔Green(8082) 무중단 전환 & 자동 롤백
└── src/
    ├── main/
    │   ├── java/com/example/my_blog/
    │   │   ├── config/                # SecurityConfig, auth(PrincipalDetail, PrincipalDetailService)
    │   │   ├── controller/            # BoardController, UserController, AdminController
    │   │   │   └── api/               # BoardApi, UserApi, AdminApi, NotificationApi
    │   │   ├── dto/                   # ResponseDto, BoardLikeResponseDto, NotificationDto 등
    │   │   ├── handler/               # GlobalExceptionHandler (REST API 예외 표준화)
    │   │   ├── model/                 # User, Category, Board, Reply, BoardLike, Notification
    │   │   ├── repository/            # JPA Repositories (배치 집계 · 닉네임 검색 · 연쇄 정리)
    │   │   └── service/               # BoardService, UserService, AdminService
    │   └── resources/
    │       ├── application.yml / application-prod.yml
    │       ├── static/                # css/style.css, js/(board,user,editor,notification).js, image/
    │       └── templates/             # index.html, layout/, board/, user/, admin/
    └── test/java/com/example/my_blog/ # 총 46개 자동화 테스트 (service · controller · config)
        ├── config/                    # BoardPublicReadSecurityTest, AdminAccessSecurityTest
        ├── controller/                # UserControllerKakaoCancelTest
        └── service/                   # BoardServiceAuthTest, UserNicknameAndUpdateTest,
                                       # UserServiceWithdrawTest, AdminServiceTest
```

---

## 8. 로컬 실행 방법

### 1) 저장소 복제
```bash
git clone https://github.com/RK0918/Springboot-JPA-Blog.git
cd Springboot-JPA-Blog
```

### 2) 로컬 설정 파일 생성 (`src/main/resources/application-local.yml`)
`application-local.yml`은 `.gitignore`에 제외되어 있으므로 아래 템플릿으로 직접 생성합니다.

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/blog?serverTimezone=Asia/Seoul&createDatabaseIfNotExist=true
    username: <YOUR_DB_USERNAME>
    password: <YOUR_DB_PASSWORD>
  jpa:
    hibernate:
      ddl-auto: update

cos:
  key: <YOUR_OAUTH_INTERNAL_KEY>

kakao:
  client-id: <YOUR_KAKAO_REST_API_KEY>
  redirect-uri: http://localhost:8000/auth/kakao/callback
  admin-key: <YOUR_KAKAO_ADMIN_KEY>
```

### 3) 자동화 테스트 실행 및 서버 구동
```bash
# 전체 단위 · 컨트롤러 · 보안 테스트 실행 (46개 테스트)
./gradlew test --tests "com.example.my_blog.service.*" --tests "com.example.my_blog.controller.*" --tests "com.example.my_blog.config.*"

# 로컬 서버 실행 (기본 프로파일: local, 포트: 8000)
./gradlew bootRun
```

---

## 9. 개발 마일스톤 (Completed)

- [x] **Phase 1**: JSP → Thymeleaf 마이그레이션 & 단일 `bootJar` 패키징 (`legacy/jsp` 보존)
- [x] **Phase 2**: 서버 측 IDOR `403` 방어 · 프로파일/민감정보 분리 · 회원탈퇴 `SET NULL` 익명화 · Kakao `RestClient` Unlink
- [x] **Phase 3**: AWS EC2 + Private RDS + Docker + GHCR + GitHub Actions + Nginx Blue-Green 무중단 배포 & HTTPS(`cocomi.cloud`)
- [x] **v1.1 ~ v1.4**: 닉네임 중복 방지 · `/admin` RBAC 관리자 대시보드 · 커스텀 카테고리 & 공지 권한 보호 · 3단계 포털 개편 · Safari 다크모드 PNG 로고
- [x] **v1.5 ~ v1.8**: `BoardLike` 추천 & 인기글 · Quill 2 에디터(자동 이미지 압축) · 통합/닉네임 검색 · `Notification` 구름 알림종 · 삭제 글 `notFound` 폴백 · 공지 `NEW` 배지 (46 Tests Passing)
