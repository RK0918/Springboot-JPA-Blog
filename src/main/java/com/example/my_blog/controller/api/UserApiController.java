package com.example.my_blog.controller.api;


import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.dto.PasswordChangeRequestDto;
import com.example.my_blog.dto.ResponseDto;
import com.example.my_blog.dto.UserWithdrawRequestDto;
import com.example.my_blog.model.RoleType;
import com.example.my_blog.model.User;
import com.example.my_blog.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.*;

// 여긴 나중에 어플로도 사용 가능하기 때문에 data만 리턴할거기 때문에
// @RestController
@RestController
public class UserApiController {


    @Autowired
    private UserService userService;
    // 회원수정 시 session 변경을 위해 spring security에서
    // 먼저 AuthenticaitonManager 를 생성하여 bean에 등록
    // 이후 UserService에서 di하여 사용, 이후 아래 회원수정()메서드에서 세션등록
    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private SecurityContextRepository securityContextRepository;


/*    // 아래  login() 함수에서 HttpSession session을 매개변수로 받아도 되지만
    // 그냥 @Autowired를 통해서 di해도 됨
    @Autowired
    private HttpSession session;*/


    // 1. 회원가입 api ( jquery(user.js) 에 의해 작동 )
    // 요청받는게 JSON이므로 @RequestBody
    @PostMapping("/auth/joinProc")
    public ResponseDto<Integer> save(@RequestBody User user) {
        System.out.println("UserApiController : save 호출됨");

        // 일반 회원가입 API에서는 소셜 로그인 위변조를 막기 위해 oauth를 강제로 null 고정
        user.setOauth(null);
        user.setRole(RoleType.USER);
        userService.회원가입(user);
        // status -> OK 보다는 value()로 설정하  여 200(성공), 500(실퍠) 상태값을 보여주는게 좋음
        return new ResponseDto<Integer>(HttpStatus.OK.value(), 1);
        // user.js에서 done(fucntion(resp){})에서 위 코드에 다라서
        // resp에 HttpStatus.OK, 1 이 반환됨.


        // 2. 로그인 api 는 필요하지 않나요? -> 스프링 시큐리티에서 로그인 세션을 가로챔
        // 따라서 SecurityConfig -> loginProcessingUrl() 참고
    }

    @PutMapping("/user")
    public ResponseDto<Integer> update(
            @RequestBody User user,
            @AuthenticationPrincipal PrincipalDetail principal,
            HttpServletRequest request,
            HttpServletResponse response) {
        // 요청 JSON의 id/username 위변조를 막기 위해 세션 로그인 유저 정보로 강제 고정
        User loginUser = principal.getUser();
        user.setId(loginUser.getId());
        user.setUsername(loginUser.getUsername());

        User updatedUser = userService.회원수정(user);

        // 일반(비번 변경/미변경)·카카오 회원 모두 갱신된 닉네임이 세션에 즉시 반영되도록 SecurityContext 재저장
        PrincipalDetail updatedPrincipal = new PrincipalDetail(updatedUser);
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                updatedPrincipal, null, updatedPrincipal.getAuthorities()
        );
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(authentication);
        SecurityContextHolder.setContext(securityContext);
        securityContextRepository.saveContext(securityContext, request, response);

        return new ResponseDto<Integer>(HttpStatus.OK.value(), 1);
    }

    @PutMapping("/user/password")
    public ResponseDto<Integer> changePassword(
            @RequestBody PasswordChangeRequestDto dto,
            @AuthenticationPrincipal PrincipalDetail principal,
            HttpServletRequest request,
            HttpServletResponse response) {
        User updatedUser = userService.비밀번호변경(
                principal.getUser().getId(),
                dto.getCurrentPassword(),
                dto.getNewPassword(),
                dto.getConfirmPassword()
        );

        PrincipalDetail updatedPrincipal = new PrincipalDetail(updatedUser);
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                updatedPrincipal, null, updatedPrincipal.getAuthorities()
        );
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(authentication);
        SecurityContextHolder.setContext(securityContext);
        securityContextRepository.saveContext(securityContext, request, response);

        return new ResponseDto<Integer>(HttpStatus.OK.value(), 1);
    }


    @DeleteMapping("/user")
    public ResponseDto<Integer> withdraw(
            @RequestBody(required = false) UserWithdrawRequestDto dto,
            @AuthenticationPrincipal PrincipalDetail principal,
            HttpServletRequest request,
            HttpServletResponse response) {
        String password = (dto != null) ? dto.getPassword() : null;
        userService.회원탈퇴(principal.getUser().getId(), password);

        // 탈퇴 직후 기존 세션과 SecurityContext를 즉시 무효화해 재접근 차단
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        new SecurityContextLogoutHandler().logout(request, response, auth);

        return new ResponseDto<Integer>(HttpStatus.OK.value(), 1);
    }

















/*    // 전통적인 방식의 로그인 방식
    @PostMapping("/api/user/login")
    // @Autowired 없이 login(@RequestBody User user, HttpSession session) 도 가능
    public ResponseDto<Integer> login(@RequestBody User user) {
        System.out.println("UserApiController : login 호출");
        User principal = userService.로그인(user); // 로그인 기능 만들러 가야됨.


        // 아닐 경우 세션을 만들어주면 되는데 -> 스프링에서 위 함수에 매개변수로 session을 받을 수 있음
        if (principal != null) {
            session.setAttribute("principal", principal);
        }

        return new ResponseDto<Integer>(HttpStatus.OK.value(), 1);
    }
*/

}
