# SpringBoot JPA Blog

Spring Boot 3.5와 Spring Data JPA, Spring Security 6 기반으로 직접 설계·고도화한 개인 블로그 플랫폼입니다.  
단순 CRUD 구현을 넘어 **JSP → Thymeleaf 마이그레이션, 서버 측 IDOR 보안 방어, 회원탈퇴 익명화, 카카오 OAuth 2.0 연동 및 단위 테스트 검증**까지 실무 관점으로 개선했습니다.

<p align="center">
  <img src="https://img.shields.io/badge/Java-17-ED8B00?style=flat-square&logo=openjdk&logoColor=white" alt="Java 17" />
  <img src="https://img.shields.io/badge/Spring_Boot-3.5.9-6DB33F?style=flat-square&logo=springboot&logoColor=white" alt="Spring Boot 3.5.9" />
  <img src="https://img.shields.io/badge/Spring_Security-6-6DB33F?style=flat-square&logo=springsecurity&logoColor=white" alt="Spring Security 6" />
  <img src="https://img.shields.io/badge/Spring_Data_JPA-Hibernate_6-59666C?style=flat-square&logo=hibernate&logoColor=white" alt="Spring Data JPA" />
  <img src="https://img.shields.io/badge/Thymeleaf-005F0F?style=flat-square&logo=thymeleaf&logoColor=white" alt="Thymeleaf" />
  <img src="https://img.shields.io/badge/MySQL-8.0-4479A1?style=flat-square&logo=mysql&logoColor=white" alt="MySQL 8.0" />
  <img src="https://img.shields.io/badge/Gradle-8.14-02303A?style=flat-square&logo=gradle&logoColor=white" alt="Gradle" />
  <img src="https://img.shields.io/badge/JUnit5_&_Mockito-15_Tests_Passing-25A162?style=flat-square&logo=junit5&logoColor=white" alt="JUnit 5" />
</p>

---

## 1. 프로젝트 소개

- **개발 형태**: 개인 프로젝트 (백엔드 아키텍처 설계 · 구현 · 보안 고도화)
- **브랜치 전략**:
  - `master`: Thymeleaf 전환 · API 보안 검증 · 탈퇴 익명화 · 닉네임 분리 등 최신 고도화 버전 (단일 JAR 패키징 지원)
  - `legacy/jsp`: 초기 JSP/JSTL 구현 원본 영구 백업

---

## 2. 기술 스택

| 구분 | 기술 |
| :--- | :--- |
| **Language** | Java 17 (LTS), JavaScript (ES6) |
| **Backend** | Spring Boot 3.5.9, Spring MVC, Spring Data JPA (Hibernate 6), Spring Boot Actuator |
| **Security & Auth** | Spring Security 6 (Lambda DSL), BCrypt, Kakao OAuth 2.0 (Login & Admin Key Unlink) |
| **Database** | MySQL 8.0 (`utf8mb4`) |
| **View & UI** | Thymeleaf, Thymeleaf Spring Security 6 Extras, Bootstrap 4, Summernote, jQuery / AJAX |
| **Test & Build** | JUnit 5, Mockito, AssertJ, Gradle 8.14 (`bootJar`) |
| **Deploy (In Progress)** | Docker, GitHub Actions, GHCR, AWS EC2 (Ubuntu), AWS RDS, Nginx Blue-Green |

---

## 3. 아키텍처 & 요청 처리 흐름

```txt
[Client (Thymeleaf / AJAX)]
          │  HTTP Request (JSESSIONID / JSON)
          ▼
[Spring Security 6 FilterChain] ── URL 인가 · BCrypt 인증 · HttpSessionSecurityContextRepository
          │
          ▼
[Controller Layer]
  ├─ View Controller (@Controller)       : 화면 렌더링 (BoardController, UserController)
  └─ API Controller  (@RestController)   : JSON REST API (BoardApiController, UserApiController)
          │
          ▼
[Service Layer (@Transactional)]         : 작성자 권한 검증(IDOR 방어) · 더티체킹 · 탈퇴 익명화 · Kakao Unlink
          │
          ▼
[Repository Layer (Spring Data JPA)]     : JPQL 벌크 UPDATE · Pageable 페이징 · Native Query
          │
          ▼
[MySQL 8.0]                              : User (1) ── (N) Board (1) ── (N) Reply
```

---

## 4. 주요 기능

### 회원 · 인증 · 개인정보 보호
- **일반 회원가입 / 로그인 / 수정**: BCrypt 단방향 해시 암호화, 세션 기반 인증 유지, 비밀번호 미입력 시 닉네임만 단독 수정 및 Security 6 세션 즉시 동기화
- **카카오 OAuth 2.0 소셜 로그인**: 인가 코드 → 액세스 토큰 → 프로필 조회 → 자동 가입 및 `SecurityContextRepository.saveContext()` 명시적 세션 영속화
- **개인정보(이메일) 비노출 설계**: 로그인 식별자(`username`)와 화면 표시명(`nickname`) 분리, 레거시 카카오 회원 자동 마스킹(`카카오유저_****`)
- **회원탈퇴 & 작성자 익명화**: 일반 회원 비밀번호 검증 / 카카오 회원 `RestClient` 기반 Admin Key Unlink 호출 후, 게시글·댓글은 삭제하지 않고 `SET NULL` 익명화(`탈퇴한 유저`) + 즉시 세션 무효화

### 게시판 & 댓글
- **게시글 CRUD & 페이징**: Summernote 리치 에디터 본문 작성, 10개 단위 컴팩트 리스트(행 전체 클릭 · 우측 `88×60` 중앙 정렬 썸네일 · 당일 시간/이전 날짜 표시)
- **댓글 작성 / 삭제**: `ReplySaveRequestDto` + `@Modifying` 네이티브 쿼리, 작성자·작성일시(`yyyy.MM.dd HH:mm`) 2줄 레이아웃
- **서버 측 접근 제어**: 게시글 수정·삭제, 댓글 작성·삭제, 회원정보 수정 시 `@AuthenticationPrincipal` 기반 본인 일치 검증 (타인 요청 시 `403 Forbidden`)

---

## 5. 핵심 엔지니어링 & 트러블슈팅 하이라이트

<details>
<summary><b>1) JSP → Thymeleaf 마이그레이션 및 단일 JAR 패키징</b></summary>

- **문제**: Spring Boot 3 + 내장 톰캣 환경에서 JSP는 단일 JAR 실행 제약이 있어 Docker/CI 기반 무중단 배포에 불리함.
- **해결**: 원본을 `legacy/jsp` 브랜치로 보존한 뒤, JSP/JSTL 의존성을 제거하고 9개 템플릿을 Thymeleaf + `thymeleaf-extras-springsecurity6`로 전면 전환. `server.shutdown: graceful`과 `/actuator/health`를 추가해 단일 `bootJar` 빌드 검증 완료.

</details>

<details>
<summary><b>2) API 서버 측 작성자 권한 검증 (IDOR / BOLA 취약점 방어)</b></summary>

- **문제**: 초기 구현은 화면(View)에서만 타인의 수정·삭제 버튼을 숨겼기 때문에 API 직접 호출 시 남의 글·댓글·계정을 변경/삭제할 수 있는 IDOR 취약점이 존재.
- **해결**: `BoardApiController`, `UserApiController`에서 클라이언트 입력 ID 대신 `@AuthenticationPrincipal`의 세션 사용자 ID를 서비스로 전달해 소유자 일치 여부를 검증하고, 불일치 시 `AccessDeniedException` → 실제 HTTP `403 Forbidden`을 반환하도록 개선.

</details>

<details>
<summary><b>3) Spring Security 6 수동 인증 시 리다이렉트 후 세션 유실 해결</b></summary>

- **문제**: 카카오 콜백과 회원수정 직후 `SecurityContextHolder.getContext().setAuthentication()`만 호출하면 `redirect:/` 이후 새 요청에서 로그인 상태가 풀리는 현상 발생.
- **해결**: Security 6의 명시적 세션 저장 정책에 맞춰 `HttpSessionSecurityContextRepository`를 Bean으로 등록하고, 인증 갱신 직후 `securityContextRepository.saveContext(context, request, response)`를 호출해 세션을 안정적으로 유지.

</details>

<details>
<summary><b>4) 회원탈퇴 시 FK 무결성 보호 및 게시글·댓글 SET NULL 익명화</b></summary>

- **문제**: 회원 삭제 시 참조 중인 게시글·댓글의 외래 키 제약조건 충돌 및 커뮤니티 콘텐츠 유실 문제.
- **해결**: `BoardRepository` / `ReplyRepository`에 `@Modifying(clearAutomatically = true, flushAutomatically = true)` 벌크 `UPDATE ... SET user = null`을 적용해 1차 캐시 충돌 없이 작성자 FK만 해제하고, 화면에서는 `탈퇴한 유저`로 안전하게 렌더링. 탈퇴 직후 `SecurityContextLogoutHandler().logout()`으로 기존 세션을 즉시 무효화.

</details>

<details>
<summary><b>5) 프로파일 분리 및 민감정보 외부화</b></summary>

- **문제**: `application.yml` 단일 파일에 DB 비밀번호와 카카오 API 키가 포함되어 저장소 유출 위험 존재.
- **해결**: `application.yml`(공통) / `application-local.yml`(`.gitignore` 제외) / `application-prod.yml`(`${DB_URL}`, `${DB_PASSWORD}`, `${COS_KEY}`, `${KAKAO_*}`, `ddl-auto: validate`)로 3분할.

</details>

---

## 6. 주요 API 명세

| 영역 | Method | Endpoint | 인증 | 설명 |
| :--- | :---: | :--- | :---: | :--- |
| **회원** | `POST` | `/auth/joinProc` | X | 일반 회원가입 (BCrypt 암호화) |
| **회원** | `GET` | `/auth/kakao/callback` | X | 카카오 OAuth 2.0 콜백 및 로그인 |
| **회원** | `PUT` | `/user` | O (본인) | 닉네임·이메일·비밀번호 수정 및 세션 갱신 |
| **회원** | `DELETE` | `/user` | O (본인) | 회원탈퇴 (비번 검증 / Kakao Unlink + 익명화 + 로그아웃) |
| **게시글** | `POST` | `/api/board` | O | 게시글 등록 |
| **게시글** | `PUT` | `/api/board/{id}` | O (작성자) | 게시글 수정 (권한 불일치 시 `403`) |
| **게시글** | `DELETE` | `/api/board/{id}` | O (작성자) | 게시글 삭제 (권한 불일치 시 `403`) |
| **댓글** | `POST` | `/api/board/{boardId}/reply` | O | 댓글 작성 (세션 작성자 강제 주입) |
| **댓글** | `DELETE` | `/api/board/{boardId}/reply/{replyId}` | O (작성자) | 댓글 삭제 (권한 불일치 시 `403`) |
| **운영** | `GET` | `/actuator/health` | X | 무중단 배포 헬스체크 엔드포인트 |

---

## 7. 프로젝트 구조

```txt
src/
├── main/
│   ├── java/com/example/my_blog/
│   │   ├── config/          # SecurityConfig, auth(PrincipalDetail, PrincipalDetailService)
│   │   ├── controller/      # BoardController, UserController, api(BoardApiController, UserApiController)
│   │   ├── dto/             # ResponseDto, ReplySaveRequestDto, UserWithdrawRequestDto
│   │   ├── handler/         # GlobalExceptionHandler (400 / 403 / 500 예외 분기)
│   │   ├── model/           # User, Board, Reply, RoleType, OAuthToken, KakaoProfile
│   │   ├── repository/      # UserRepository, BoardRepository, ReplyRepository
│   │   └── service/         # UserService, BoardService
│   └── resources/
│       ├── application.yml / application-prod.yml
│       ├── static/          # css/style.css, js/board.js, js/user.js, image/
│       └── templates/       # index.html, layout/, board/, user/ (Thymeleaf)
└── test/
    └── java/com/example/my_blog/service/
        ├── BoardServiceAuthTest.java        # IDOR 권한 검증 & 익명 게시글/댓글 null 안전성
        ├── UserServiceWithdrawTest.java     # 일반/카카오 탈퇴 · Unlink · 익명화 순서 검증
        └── UserNicknameAndUpdateTest.java   # 레거시 카카오 마스킹 & 닉네임 수정 검증
```

---

## 8. 로컬 실행 방법

### 1) 저장소 복제
```bash
git clone https://github.com/RK0918/Springboot-JPA-Blog.git
cd Springboot-JPA-Blog
```

### 2) 로컬 설정 파일 생성 (`src/main/resources/application-local.yml`)
`application-local.yml`은 `.gitignore`에 포함되어 있으므로 아래 템플릿으로 직접 생성합니다.

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/blog?serverTimezone=Asia/Seoul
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

### 3) 단위 테스트 검증 및 실행
```bash
# 서비스 단위 테스트 실행 (15개 테스트)
./gradlew test --tests "com.example.my_blog.service.*"

# 로컬 서버 실행 (기본 프로파일: local, 포트: 8000)
./gradlew bootRun
```
- 접속 주소: `http://localhost:8000`

---

## 9. 개발 로드맵 & 진행 현황

- [x] **Phase 1**: JSP → Thymeleaf 마이그레이션 & 단일 JAR(`bootJar`) 패키징 (`legacy/jsp` 백업)
- [x] **Phase 2-①**: API 서버 측 작성자 권한 검증 (IDOR 방어 · `403 Forbidden`) & 예외 처리 표준화
- [x] **Phase 2-②**: `local` / `prod` 프로파일 분리 및 DB·OAuth 민감정보 환경변수화
- [x] **Phase 2-③**: 회원탈퇴 `SET NULL` 익명화 · Kakao Admin Key Unlink · 닉네임 분리 · 메인 UI 개편 · 단위 테스트 15종 구축
- [ ] **Phase 3**: AWS EC2 + RDS + Docker + GHCR + GitHub Actions + Nginx Blue-Green 무중단 배포 & HTTPS 적용
