package com.example.my_blog.service;


import com.example.my_blog.model.RoleType;
import com.example.my_blog.model.User;
import com.example.my_blog.repository.BoardLikeRepository;
import com.example.my_blog.repository.BoardRepository;
import com.example.my_blog.repository.NotificationRepository;
import com.example.my_blog.repository.ReplyRepository;
import com.example.my_blog.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.regex.Pattern;

// 스프링이 컴포넌트 스캔을 통해서 Bean에 등록, IoC를 해줌
@Service
public class UserService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    // 일반 회원가입 아이디: 한글·특수문자 불가, 영문과 숫자를 반드시 모두 포함한 4자 이상
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d)[A-Za-z\\d]{4,}$");
    // 닉네임 길이 제한: ASCII(영문·숫자·기호) 1단위(최대 16자), 한글 등 비-ASCII 2단위(최대 8자)
    public static final int MAX_NICKNAME_UNITS = 16;
    // 한글 초성·모음 단독 입력(ㄱ~ㅎ, ㅏ~ㅣ 등 자모) 차단
    private static final Pattern HANGUL_JAMO_PATTERN = Pattern.compile("[\\u3131-\\u318E\\u1100-\\u11FF]");

    @Autowired
    private BoardRepository boardRepository;

    @Autowired
    private BoardLikeRepository boardLikeRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private ReplyRepository replyRepository;

    @Value("${kakao.admin-key}")
    private String kakaoAdminKey;

    @Autowired
    private UserRepository userRepository;

    // 패스워드를 해쉬함수로 바꿔줌
    @Autowired
    private BCryptPasswordEncoder encoder;

    @Transactional(readOnly = true)
    public User 회원찾기(String username) {

        User user = userRepository.findByUsername(username).orElseGet(() -> {
            // 여기서는 만약 회원을 못찾았을 경우 빈객체()로 반환했지만
            // new User("fase", "FADs") 이렇게 객체를 보낼 수도 있음
            return new User();


        });
        // null 이 될 수도 있으므로 그냥 get()인데 지금은 orElseGet()이므로 null값이 아닌
        // 빈 객체가 반환됨 (만약 usernanme을 찾았을 때 없다면)
        return user;
    }

    @Transactional(readOnly = true)
    public String 카카오기본닉네임생성(String kakaoIdStr) {
        String tail = kakaoIdStr.length() > 4 ? kakaoIdStr.substring(kakaoIdStr.length() - 4) : kakaoIdStr;
        String candidate = "코코미_" + tail;
        // 4자리 끝번호가 우연히 기존 닉네임과 겹치면 전체 카카오 ID를 붙여 충돌 방지
        return userRepository.existsByNickname(candidate) ? "코코미_" + kakaoIdStr : candidate;
    }

    @Transactional
    public void 회원가입(User user) {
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

        // 이메일은 선택 항목(공란 허용, NOT NULL 컬럼 호환을 위해 빈 문자열 저장). 입력 시 형식 검증
        String email = (user.getEmail() == null) ? "" : user.getEmail().trim();
        if (!email.isEmpty() && !EMAIL_PATTERN.matcher(email).matches()) {
            throw new IllegalArgumentException("이메일 형식에 맞지 않습니다.");
        }

        String finalNickname = (user.getNickname() == null || user.getNickname().isBlank())
                ? username
                : user.getNickname().trim();
        if (!isSocial) {
            validateNicknameLength(finalNickname);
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
    public User 비밀번호변경(int loginUserId, String currentPassword, String newPassword, String confirmPassword) {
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

    @Transactional
    public User 회원수정(User user) {
        // 수정시에는 영속성 컨텍스트 User 오브젝트를 영속화시키고, 영속화된 User 오브젝트를 수정
        User persistance = userRepository.findById(user.getId()).orElseThrow(() -> {
            return new IllegalArgumentException("회원 찾기 실패");
        });

        // 일반·카카오 회원 모두 닉네임 변경 가능 (길이 제한 + 타인과의 중복 불가)
        if (user.getNickname() != null && !user.getNickname().isBlank()) {
            String newNickname = user.getNickname().trim();
            validateNicknameLength(newNickname);
            if (userRepository.existsByNicknameAndIdNot(newNickname, persistance.getId())) {
                throw new IllegalArgumentException("이미 사용 중인 닉네임입니다.");
            }
            persistance.setNickname(newNickname);
        }

        // 일반 가입 회원만 비밀번호 변경 허용 (비워두면 기존 비밀번호 유지한 채 닉네임만 수정 가능)
        if (persistance.getOauth() == null || persistance.getOauth().isEmpty()) {
            if (user.getPassword() != null && !user.getPassword().isBlank()) {
                String encPassword = encoder.encode(user.getPassword());
                persistance.setPassword(encPassword);
            }
        }
        if (user.getEmail() != null && !user.getEmail().isBlank()) {
            persistance.setEmail(user.getEmail());
        }

        return persistance;
    }

    private void validateNicknameLength(String nickname) {
        if (HANGUL_JAMO_PATTERN.matcher(nickname).find()) {
            throw new IllegalArgumentException("닉네임에는 한글 초성·모음(ㄱ~ㅎ, ㅏ~ㅣ)을 사용할 수 없습니다.");
        }
        int units = nickname.codePoints().map(cp -> cp <= 0x7F ? 1 : 2).sum();
        if (units > MAX_NICKNAME_UNITS) {
            throw new IllegalArgumentException("닉네임은 한글 8자, 영문 16자 이하로 입력해주세요.");
        }
    }

    @Transactional
    public void 회원탈퇴(int loginUserId, String rawPassword) {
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

        // 2. 알림·추천 기록을 정리하고 게시글·댓글은 작성자 FK만 NULL(익명화)로 분리한 뒤 회원 계정만 삭제
        notificationRepository.deleteByReceiverId(loginUserId);
        boardLikeRepository.deleteByUserId(loginUserId);
        replyRepository.detachUser(loginUserId);
        boardRepository.detachUser(loginUserId);
        userRepository.deleteById(loginUserId);
    }

    // package-private으로 유지해 단위 테스트(@Spy)에서 외부 카카오 API 호출만 격리 모킹 가능
    void unlinkKakaoUser(Long kakaoId) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("target_id_type", "user_id");
        body.add("target_id", String.valueOf(kakaoId));

        // Spring Boot 3.5 공식 동기 HTTP 클라이언트 RestClient로 Kakao Admin Key Unlink 호출
        RestClient.create()
                .post()
                .uri("https://kapi.kakao.com/v1/user/unlink")
                .header(HttpHeaders.AUTHORIZATION, "KakaoAK " + kakaoAdminKey)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }











/* 전통적인 로그인방식
    @Transactional(readOnly = true) // Select 할때 트랜잭션 시작, 서비스 종료시에 트랜잭션 종료 (정합성 유지시킬 수 있음)
    public User 로그인(User user) {
        //  userRepository에 해당 기능이 없어서 따로 만들어줘야 함.
        return userRepository.findByUsernameAndPassword(user.getUsername(), user.getPassword());


    }
*/

}
