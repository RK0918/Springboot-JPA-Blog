package com.example.my_blog.controller;


import com.example.my_blog.model.KakaoProfile;
import com.example.my_blog.model.OAuthToken;
import com.example.my_blog.model.User;
import com.example.my_blog.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.client.RestClient;

@Controller
public class UserController {
// 인증이 안된 사용자들이 출입할 수 있는 경로를 /auth/** 허용
// 그냥 주소가 / 이면 index.jsp 허용
// static 이하에 있는 /js/**, /css/**, /image/**


    @Value("${cos.key}")
    private String coskey;

    @Value("${kakao.client-id}")
    private String kakaoClientId;

    @Value("${kakao.redirect-uri}")
    private String kakaoRedirectUri;

    // SecurityConfig에서 Bean으로 등록해야됨.
    @Autowired
    private SecurityContextRepository securityContextRepository;

    // 카카오 로그인을 위한 기존의 userApinController에서 가져옴)
    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private UserService userService;

    @GetMapping("/auth/joinForm")
    public String joinForm() {
        return "user/joinForm";
    }

    @GetMapping("/auth/loginForm")
    public String loginForm(Model model) {
        String kakaoLoginUrl = "https://kauth.kakao.com/oauth/authorize"
                + "?response_type=code"
                + "&client_id=" + kakaoClientId
                + "&redirect_uri=" + kakaoRedirectUri;
        model.addAttribute("kakaoLoginUrl", kakaoLoginUrl);
        return "user/loginForm";
    }


    // 원래는 컨트롤러에 모든 코드를 넣는 것보단
    // 컨트롤러 - 서비스 분리시켜서 하는게 좋음(이해를 위해 일단 진행)
    @GetMapping("/auth/kakao/callback")
    //원래 아래 String 앞에 @ResponseBody가 있었는데 지워줘야 view리졸버가 파일을 찾아감
    public String kakaoCallback(
            String code,
            HttpServletRequest request,
            HttpServletResponse response) { // Data를 응답(리턴)해주는 컨트롤러 함수
        // 위에서 requset, response를 추가하는 이유는 인증 정보를
        // 세션에 저장할 때 현재 HTTP 요청과 응답 객체가 필요하기 때문


        RestClient restClient = RestClient.create();

        // 1. 카카오 인가 코드로 액세스 토큰 요청 (RestClient 체이닝으로 헤더/바디 순서 실수 원천 차단)
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("grant_type", "authorization_code");
        params.add("client_id", kakaoClientId);
        params.add("redirect_uri", kakaoRedirectUri);
        params.add("code", code);

        OAuthToken oAuthToken = restClient.post()
                .uri("https://kauth.kakao.com/oauth/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(params)
                .retrieve()
                .body(OAuthToken.class);

        if (oAuthToken == null || oAuthToken.getAccess_token() == null) {
            throw new IllegalStateException("카카오 액세스 토큰 발급에 실패했습니다.");
        }

        // 2. 발급받은 액세스 토큰으로 카카오 사용자 프로필 조회 (Jackson 자동 역직렬화)
        KakaoProfile kakaoProfile = restClient.post()
                .uri("https://kapi.kakao.com/v2/user/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + oAuthToken.getAccess_token())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .retrieve()
                .body(KakaoProfile.class);

        if (kakaoProfile == null || kakaoProfile.getId() == null) {
            throw new IllegalStateException("카카오 사용자 프로필 조회에 실패했습니다.");
        }

        // 카카오 프로필에서 초기 닉네임 추출 (이메일 대신 화면 표시용으로 사용, 추후 회원정보에서 직접 수정 가능)
        String kakaoIdStr = String.valueOf(kakaoProfile.getId());
        String kakaoNickname = null;
        if (kakaoProfile.getKakao_account() != null && kakaoProfile.getKakao_account().getProfile() != null) {
            kakaoNickname = kakaoProfile.getKakao_account().getProfile().getNickname();
        }
        if ((kakaoNickname == null || kakaoNickname.isBlank()) && kakaoProfile.getProperties() != null) {
            kakaoNickname = kakaoProfile.getProperties().getNickname();
        }
        if (kakaoNickname == null || kakaoNickname.isBlank()) {
            String tail = kakaoIdStr.length() > 4 ? kakaoIdStr.substring(kakaoIdStr.length() - 4) : kakaoIdStr;
            kakaoNickname = "카카오유저_" + tail;
        }

        String kakaoEmail = (kakaoProfile.getKakao_account() != null && kakaoProfile.getKakao_account().getEmail() != null)
                ? kakaoProfile.getKakao_account().getEmail()
                : "kakao_" + kakaoIdStr + "@kakao.local";

        // 신규 가입은 이메일이 노출되지 않는 kakao_{id} 형식을 사용하고, 기존 레거시(email_{id}) 계정도 함께 호환 조회
        String newUsername = "kakao_" + kakaoIdStr;
        String legacyUsername = kakaoEmail + "_" + kakaoIdStr;

        User originuser = userService.회원찾기(newUsername);
        if (originuser.getUsername() == null) {
            originuser = userService.회원찾기(legacyUsername);
        }

        String loginUsername;
        if (originuser.getUsername() == null) {
            User kakaouser = User.builder()
                    .username(newUsername)
                    .nickname(kakaoNickname)
                    .password(coskey)
                    .email(kakaoEmail)
                    .oauth("kakao")
                    .build();
            userService.회원가입(kakaouser);
            loginUsername = newUsername;
        } else {
            loginUsername = originuser.getUsername();
        }

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(loginUsername, coskey)
        );

        // Spring Security 6: 새 컨텍스트에 인증을 담고 세션에 명시적으로 저장해야 redirect 후 로그인 유지됨
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(authentication);
        SecurityContextHolder.setContext(securityContext);
        securityContextRepository.saveContext(securityContext, request, response);

        return "redirect:/";
    }

    // HttpHeader 오브젝트 생성

    @GetMapping("/user/updateForm")
    public String UpdateForm() {
        return "user/updateForm";
    }

    @GetMapping("/user/withdrawForm")
    public String withdrawForm() {
        return "user/withdrawForm";
    }


}