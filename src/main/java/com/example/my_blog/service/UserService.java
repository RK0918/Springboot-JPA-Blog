package com.example.my_blog.service;

import com.example.my_blog.model.RoleType;
import com.example.my_blog.model.User;
import com.example.my_blog.repository.BoardLikeRepository;
import com.example.my_blog.repository.BoardRepository;
import com.example.my_blog.repository.MessageRepository;
import com.example.my_blog.repository.NotificationRepository;
import com.example.my_blog.repository.ReplyRepository;
import com.example.my_blog.repository.ReportRepository;
import com.example.my_blog.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class UserService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    // 일반 회원가입 아이디: 한글·특수문자 불가, 영문과 숫자를 반드시 모두 포함한 4자 이상
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d)[A-Za-z\\d]{4,}$");
    // 일반 회원가입 비밀번호: 특수문자 1개 이상 포함 필수
    private static final Pattern PASSWORD_SPECIAL_PATTERN = Pattern.compile("[^A-Za-z0-9\\s]");
    // 닉네임 길이 제한: ASCII(영문·숫자·기호) 1단위(최대 16자), 한글 등 비-ASCII 2단위(최대 8자)
    public static final int MAX_NICKNAME_UNITS = 16;
    // 한글 초성·모음 단독 입력(ㄱ~ㅎ, ㅏ~ㅣ 등 자모) 차단
    private static final Pattern HANGUL_JAMO_PATTERN = Pattern.compile("[\\u3131-\\u318E\\u1100-\\u11FF]");
    // 연속 로그인 실패 잠금 임계치
    public static final int MAX_LOGIN_FAILURES = 10;

    private final BoardRepository boardRepository;
    private final BoardLikeRepository boardLikeRepository;
    private final MessageRepository messageRepository;
    private final NotificationRepository notificationRepository;
    private final ReplyRepository replyRepository;
    private final ReportRepository reportRepository;
    private final UserRepository userRepository;
    private final BCryptPasswordEncoder encoder;

    @Value("${kakao.admin-key:}")
    private String kakaoAdminKey;

    @Transactional(readOnly = true)
    public User findByUsername(String username) {
        return userRepository.findByUsername(username).orElseGet(User::new);
    }

    @Transactional(readOnly = true)
    public boolean isUsernameAvailable(String rawUsername) {
        String username = (rawUsername == null) ? "" : rawUsername.trim();
        if (!USERNAME_PATTERN.matcher(username).matches()) {
            return false;
        }
        return !userRepository.existsByUsername(username);
    }

    @Transactional(readOnly = true)
    public String generateKakaoDefaultNickname(String kakaoIdStr) {
        String tail = kakaoIdStr.length() > 4 ? kakaoIdStr.substring(kakaoIdStr.length() - 4) : kakaoIdStr;
        String candidate = "코코미_" + tail;
        // 4자리 끝번호가 우연히 기존 닉네임과 겹치면 전체 카카오 ID를 붙여 충돌 방지
        return userRepository.existsByNickname(candidate) ? "코코미_" + kakaoIdStr : candidate;
    }

    @Transactional
    public void register(User user) {
        String username = (user.getUsername() == null) ? "" : user.getUsername().trim();
        boolean isSocial = (user.getOauth() != null && !user.getOauth().isEmpty());
        if (username.isEmpty()) {
            throw new IllegalArgumentException("아이디를 입력해주세요.");
        }
        if (username.length() < 4) {
            throw new IllegalArgumentException("아이디는 4자 이상 입력해주세요.");
        }
        if (!isSocial && !USERNAME_PATTERN.matcher(username).matches()) {
            throw new IllegalArgumentException("아이디는 영문과 숫자를 조합해서 입력해주세요. (한글·특수문자 불가)");
        }
        if (userRepository.findByUsername(username).isPresent()) {
            throw new IllegalArgumentException("이미 사용 중인 아이디입니다.");
        }

        String rawPassword = user.getPassword();
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("비밀번호를 입력해주세요.");
        }
        if (rawPassword.length() < 8) {
            throw new IllegalArgumentException("비밀번호는 8자 이상 입력해주세요.");
        }
        if (rawPassword.length() > 60) {
            throw new IllegalArgumentException("비밀번호는 60자 이하로 입력해주세요.");
        }
        if (!isSocial && !PASSWORD_SPECIAL_PATTERN.matcher(rawPassword).find()) {
            throw new IllegalArgumentException("비밀번호에는 특수문자를 1개 이상 포함해주세요.");
        }

        // 이메일은 필수·UNIQUE 항목 (소문자 정규화 + 형식·중복 검증)
        String email = (user.getEmail() == null) ? "" : user.getEmail().trim().toLowerCase(Locale.ROOT);
        if (email.isEmpty()) {
            throw new IllegalArgumentException("이메일을 입력해주세요.");
        }
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            throw new IllegalArgumentException("이메일 형식에 맞지 않습니다.");
        }
        if (userRepository.existsByEmailIgnoreCase(email)) {
            if (isSocial) {
                // 일반 계정과 소셜 이메일이 겹쳐도 DB UNIQUE 충돌 없이 소셜 전용 식별 이메일로 안전 저장
                email = username.toLowerCase(Locale.ROOT) + "@" + user.getOauth().toLowerCase(Locale.ROOT) + ".local";
            } else {
                throw new IllegalArgumentException("이미 가입된 이메일입니다.");
            }
        }

        String finalNickname = (user.getNickname() == null || user.getNickname().isBlank())
                ? username
                : user.getNickname().trim();
        if (!isSocial) {
            validateNickname(finalNickname);
        }
        if (userRepository.existsByNickname(finalNickname)) {
            throw new IllegalArgumentException("이미 사용 중인 닉네임입니다.");
        }

        user.setUsername(username);
        user.setPassword(encoder.encode(rawPassword));
        user.setEmail(email);
        user.setRole(RoleType.USER);
        user.setNickname(finalNickname);
        userRepository.save(user);
    }

    @Transactional
    public User changePassword(int loginUserId, String currentPassword, String newPassword, String confirmPassword) {
        User persistance = userRepository.findById(loginUserId)
                .orElseThrow(() -> new IllegalArgumentException("회원 찾기 실패"));

        if (persistance.getOauth() != null && !persistance.getOauth().isEmpty()) {
            throw new IllegalArgumentException("소셜 로그인 회원은 비밀번호를 변경할 수 없습니다.");
        }
        if (currentPassword == null || currentPassword.isBlank()
                || !encoder.matches(currentPassword, persistance.getPassword())) {
            throw new IllegalArgumentException("현재 비밀번호가 일치하지 않습니다.");
        }
        if (newPassword == null || newPassword.isBlank() || newPassword.length() < 8) {
            throw new IllegalArgumentException("새 비밀번호는 8자 이상 입력해주세요.");
        }
        if (!newPassword.equals(confirmPassword)) {
            throw new IllegalArgumentException("새 비밀번호가 일치하지 않습니다.");
        }

        persistance.setPassword(encoder.encode(newPassword));
        return persistance;
    }

    @Transactional(readOnly = true)
    public void verifyCurrentPassword(int loginUserId, String currentPassword) {
        User user = userRepository.findById(loginUserId)
                .orElseThrow(() -> new IllegalArgumentException("회원 찾기 실패"));
        if (user.getOauth() != null && !user.getOauth().isEmpty()) {
            throw new IllegalArgumentException("소셜 로그인 회원은 비밀번호 확인을 이용할 수 없습니다.");
        }
        if (currentPassword == null || currentPassword.isBlank()
                || !encoder.matches(currentPassword, user.getPassword())) {
            throw new IllegalArgumentException("현재 비밀번호가 일치하지 않습니다.");
        }
    }

    /**
     * 개인정보 수정 페이지의 닉네임 변경 전용 메서드.
     * 일반 회원은 현재 비밀번호 확인이 필수이며, 모든 회원은 마지막 닉네임 변경 후 6개월이 지나야 재변경 가능하다.
     */
    @Transactional
    public User updateNickname(int loginUserId, String rawNickname, String currentPassword) {
        User persistance = userRepository.findById(loginUserId)
                .orElseThrow(() -> new IllegalArgumentException("회원 찾기 실패"));

        String newNickname = (rawNickname == null) ? "" : rawNickname.trim();
        if (newNickname.isEmpty()) {
            throw new IllegalArgumentException("닉네임을 입력해주세요.");
        }
        if (newNickname.equals(persistance.getNickname())) {
            throw new IllegalArgumentException("현재 닉네임과 동일합니다.");
        }
        assertNicknameChangeAllowed(persistance);

        // 일반 가입 회원은 닉네임 저장 전 현재 비밀번호 재확인 필수
        if (persistance.getOauth() == null || persistance.getOauth().isEmpty()) {
            if (currentPassword == null || currentPassword.isBlank()
                    || !encoder.matches(currentPassword, persistance.getPassword())) {
                throw new IllegalArgumentException("현재 비밀번호가 일치하지 않습니다.");
            }
        }

        validateNickname(newNickname);
        if (userRepository.existsByNicknameAndIdNot(newNickname, persistance.getId())) {
            throw new IllegalArgumentException("이미 사용 중인 닉네임입니다.");
        }

        persistance.setNickname(newNickname);
        persistance.setNicknameUpdatedAt(Timestamp.from(Instant.now()));
        return persistance;
    }

    /**
     * 4단계(현재 비밀번호 확인 -> 현재 이메일 인증 -> 새 이메일 입력 -> 새 이메일 인증) 완료 후 최종 이메일 변경.
     */
    @Transactional
    public User changeEmail(int loginUserId, String currentPassword, String rawNewEmail) {
        User persistance = userRepository.findById(loginUserId)
                .orElseThrow(() -> new IllegalArgumentException("회원 찾기 실패"));

        if (persistance.getOauth() != null && !persistance.getOauth().isEmpty()) {
            throw new IllegalArgumentException("소셜 로그인 회원은 이메일을 변경할 수 없습니다.");
        }
        if (currentPassword == null || currentPassword.isBlank()
                || !encoder.matches(currentPassword, persistance.getPassword())) {
            throw new IllegalArgumentException("현재 비밀번호가 일치하지 않습니다.");
        }

        String newEmail = (rawNewEmail == null) ? "" : rawNewEmail.trim().toLowerCase(Locale.ROOT);
        if (newEmail.isEmpty() || !EMAIL_PATTERN.matcher(newEmail).matches()) {
            throw new IllegalArgumentException("이메일 형식에 맞지 않습니다.");
        }
        if (persistance.getEmail() != null && persistance.getEmail().trim().equalsIgnoreCase(newEmail)) {
            throw new IllegalArgumentException("현재 등록된 이메일과 동일합니다.");
        }
        if (userRepository.existsByEmailIgnoreCaseAndIdNot(newEmail, persistance.getId())) {
            throw new IllegalArgumentException("이미 사용 중인 이메일입니다.");
        }

        persistance.setEmail(newEmail);
        return persistance;
    }

    private void assertNicknameChangeAllowed(User user) {
        if (!user.canChangeNicknameNow()) {
            Timestamp nextAvailable = user.getNextNicknameChangeAvailableAt();
            String formatted = nextAvailable.toLocalDateTime().format(DateTimeFormatter.ofPattern("yyyy.MM.dd"));
            throw new IllegalArgumentException("닉네임은 6개월에 한 번만 변경할 수 있습니다. (" + formatted + " 이후 변경 가능)");
        }
    }

    /**
     * 일반 계정 로그인 실패 시 누적 횟수를 증가시키고 10회 이상이면 계정을 잠근다.
     * 존재하지 않는 계정이나 소셜 계정은 -1을 반환해 계정 존재 여부 노출을 피한다.
     */
    @Transactional
    public int recordLoginFailure(String username) {
        if (username == null || username.isBlank()) {
            return -1;
        }
        User user = userRepository.findByUsername(username.trim()).orElse(null);
        if (user == null || (user.getOauth() != null && !user.getOauth().isEmpty())) {
            return -1;
        }
        int nextAttempts = user.getFailedLoginAttempts() + 1;
        user.setFailedLoginAttempts(nextAttempts);
        if (nextAttempts >= MAX_LOGIN_FAILURES) {
            user.setAccountLocked(true);
        }
        return nextAttempts;
    }

    @Transactional
    public void resetLoginFailures(String username) {
        if (username == null || username.isBlank()) {
            return;
        }
        userRepository.findByUsername(username.trim()).ifPresent(user -> {
            if (user.getFailedLoginAttempts() > 0 || user.isAccountLocked()) {
                user.setFailedLoginAttempts(0);
                user.setAccountLocked(false);
            }
        });
    }

    @Transactional
    public void resetPasswordAndUnlock(String username, String email, String newPassword, String confirmPassword) {
        String trimmedUsername = (username == null) ? "" : username.trim();
        String trimmedEmail = (email == null) ? "" : email.trim();
        if (trimmedUsername.isEmpty()) {
            throw new IllegalArgumentException("아이디를 입력해주세요.");
        }
        User user = userRepository.findByUsername(trimmedUsername)
                .orElseThrow(() -> new IllegalArgumentException("일치하는 회원 정보를 찾을 수 없습니다."));
        if (user.getOauth() != null && !user.getOauth().isEmpty()) {
            throw new IllegalArgumentException("소셜 로그인 회원은 비밀번호를 재설정할 수 없습니다.");
        }
        if (user.getEmail() == null || !user.getEmail().trim().equalsIgnoreCase(trimmedEmail)) {
            throw new IllegalArgumentException("가입 시 등록한 이메일과 일치하지 않습니다.");
        }
        if (newPassword == null || newPassword.isBlank() || newPassword.length() < 8) {
            throw new IllegalArgumentException("새 비밀번호는 8자 이상 입력해주세요.");
        }
        if (!newPassword.equals(confirmPassword)) {
            throw new IllegalArgumentException("새 비밀번호가 일치하지 않습니다.");
        }

        user.setPassword(encoder.encode(newPassword));
        user.setFailedLoginAttempts(0);
        user.setAccountLocked(false);
    }

    @Transactional
    public User updateProfile(User user) {
        User persistance = userRepository.findById(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("회원 찾기 실패"));

        // 일반·카카오 회원 모두 닉네임 변경 가능 (6개월 쿨다운·길이·자모 제한 + 타인과의 중복 불가)
        if (user.getNickname() != null && !user.getNickname().isBlank()) {
            String newNickname = user.getNickname().trim();
            if (!newNickname.equals(persistance.getNickname())) {
                assertNicknameChangeAllowed(persistance);
                validateNickname(newNickname);
                if (userRepository.existsByNicknameAndIdNot(newNickname, persistance.getId())) {
                    throw new IllegalArgumentException("이미 사용 중인 닉네임입니다.");
                }
                persistance.setNickname(newNickname);
                persistance.setNicknameUpdatedAt(Timestamp.from(Instant.now()));
            }
        }

        // 일반 가입 회원만 비밀번호 변경 허용 (비워두면 기존 비밀번호 유지한 채 닉네임만 수정 가능)
        if (persistance.getOauth() == null || persistance.getOauth().isEmpty()) {
            if (user.getPassword() != null && !user.getPassword().isBlank()) {
                persistance.setPassword(encoder.encode(user.getPassword()));
            }
        }
        if (user.getEmail() != null && !user.getEmail().isBlank()) {
            String newEmail = user.getEmail().trim().toLowerCase(Locale.ROOT);
            if (!EMAIL_PATTERN.matcher(newEmail).matches()) {
                throw new IllegalArgumentException("이메일 형식에 맞지 않습니다.");
            }
            if (userRepository.existsByEmailIgnoreCaseAndIdNot(newEmail, persistance.getId())) {
                throw new IllegalArgumentException("이미 사용 중인 이메일입니다.");
            }
            persistance.setEmail(newEmail);
        }

        return persistance;
    }

    private void validateNickname(String nickname) {
        if (HANGUL_JAMO_PATTERN.matcher(nickname).find()) {
            throw new IllegalArgumentException("닉네임에는 한글 초성·모음(ㄱ~ㅎ, ㅏ~ㅣ)을 사용할 수 없습니다.");
        }
        int units = nickname.codePoints().map(cp -> cp <= 0x7F ? 1 : 2).sum();
        if (units > MAX_NICKNAME_UNITS) {
            throw new IllegalArgumentException("닉네임은 한글 8자, 영문 16자 이하로 입력해주세요.");
        }
    }

    @Transactional
    public void withdraw(int loginUserId, String rawPassword) {
        User user = userRepository.findById(loginUserId)
                .orElseThrow(() -> new IllegalArgumentException("회원 찾기 실패"));

        // 1. 일반 유저는 비밀번호 재확인, 카카오 유저는 앱 연결 끊기(Unlink) 수행
        if (user.getOauth() == null || user.getOauth().isEmpty()) {
            if (rawPassword == null || rawPassword.isBlank()
                    || !encoder.matches(rawPassword, user.getPassword())) {
                throw new IllegalArgumentException("비밀번호가 일치하지 않습니다.");
            }
        } else if ("kakao".equals(user.getOauth())) {
            // 이메일에 '_'가 포함될 수 있으므로 반드시 마지막 '_' 뒤에서 카카오 회원번호 추출
            int idx = user.getUsername().lastIndexOf("_");
            Long kakaoId = Long.parseLong(user.getUsername().substring(idx + 1));
            unlinkKakaoUser(kakaoId);
        }

        // 2. 알림·추천 기록을 정리하고 쪽지·게시글·댓글은 작성자/수신자 FK만 NULL(익명화)로 분리한 뒤 회원 계정만 삭제
        notificationRepository.deleteByReceiverId(loginUserId);
        boardLikeRepository.deleteByUserId(loginUserId);
        reportRepository.detachReporter(loginUserId);
        reportRepository.detachReportedUser(loginUserId);
        reportRepository.detachProcessedBy(loginUserId);
        messageRepository.detachSender(loginUserId);
        messageRepository.detachReceiver(loginUserId);
        replyRepository.detachUser(loginUserId);
        boardRepository.detachUser(loginUserId);
        userRepository.deleteById(loginUserId);
    }

    // package-private으로 유지해 단위 테스트(@Spy)에서 외부 카카오 API 호출만 격리 모킹 가능
    void unlinkKakaoUser(Long kakaoId) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("target_id_type", "user_id");
        body.add("target_id", String.valueOf(kakaoId));

        RestClient.create()
                .post()
                .uri("https://kapi.kakao.com/v1/user/unlink")
                .header(HttpHeaders.AUTHORIZATION, "KakaoAK " + kakaoAdminKey)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }
}
