package com.example.my_blog.config;

import com.example.my_blog.config.auth.LoginFailureHandler;
import com.example.my_blog.config.auth.LoginSuccessHandler;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityConfiguration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

@Configuration // 빈등록 (IoC관리)
@EnableWebSecurity // 시큐리티 필터가 등록이 된다.
@EnableMethodSecurity(prePostEnabled = true) // 특정 주소로 접근을 하면 권한 및 인증을 미리 체크하겠다는 뜻.
public class SecurityConfig {


    //@Autowired
    //private PrincipalDetailService principalDetailService;


    // Spring Security 6에서는 이전 작업만으로
    // 다음 HTTP 요청까지 인증 정보가 유지되는 것이 보장되지 않기 때문에 SpringConfig에서 반드시
    // 아래 SecurityContextRepository를 bean에 등록하고 userController에서 di해서 사용한다.
    // SecurityContext를 HTTP 세션에 저장하기 위한 Bean 등록
    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public SecurityFilterChain filterChain(
            HttpSecurity http,
            SecurityContextRepository securityContextRepository,
            ObjectProvider<LoginSuccessHandler> loginSuccessHandlerProvider,
            ObjectProvider<LoginFailureHandler> loginFailureHandlerProvider
    ) throws Exception {

        LoginSuccessHandler loginSuccessHandler = loginSuccessHandlerProvider.getIfAvailable();
        LoginFailureHandler loginFailureHandler = loginFailureHandlerProvider.getIfAvailable();

        http
                .securityContext(context -> context
                        .securityContextRepository(securityContextRepository)
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/auth/**", "/api/auth/**").permitAll()
                        .requestMatchers("/", "/boards").permitAll()
                        .requestMatchers("/js/**", "/css/**", "/image/**", "/dummy/**").permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        // 관리자 화면 및 관리자 API는 ADMIN 권한 전용
                        .requestMatchers("/admin/**", "/api/admin/**").hasRole("ADMIN")
                        // 글쓰기·수정 화면은 로그인 필수, 게시글 상세 조회(GET /board/{id})만 비로그인 허용
                        .requestMatchers("/board/saveForm", "/board/*/updateForm").authenticated()
                        .requestMatchers(HttpMethod.GET, "/board/*", "/board/category/*", "/board/category/*/popular").permitAll()
                        .anyRequest().authenticated()
                )
                .formLogin(form -> {
                    form.loginPage("/auth/loginForm")
                            .loginProcessingUrl("/auth/loginProc")
                            .defaultSuccessUrl("/");
                    if (loginSuccessHandler != null) {
                        form.successHandler(loginSuccessHandler);
                    }
                    if (loginFailureHandler != null) {
                        form.failureHandler(loginFailureHandler);
                    }
                })
                .logout(logout -> logout
                        .logoutSuccessUrl("/")
                );

        return http.build();
    }

    @Bean // Ioc가 됨.
    public BCryptPasswordEncoder encodePWD() {
        return new BCryptPasswordEncoder();
    }

    // 시큐리티가 대신 로그인해주는데 passowrd를 가로채기를 하는데
    // 해당 password가 뭘로 해쉬가 되어 회원가입이 되었는지 알아야
    // 같은 해쉬로 암호화해서 DB에 있는 해쉬랑 비교할 수 있음.
    // -> PrincipalDetail + PrincipalDetailService 클래스를
    // 만들고 @Service -> 자동으로 스프링 빈에 등록하여 작동

    // 원래 구버전에선
    // protect void configure(AuthenticationManagerBuilder auth) throws Excetpion {
    // auth.userDetailsService(principalService).passwordEncoder(encodePWD());} 를 해줘야 하나
    // 지금은 그냥 @Autowired private PrincipalDetailService principalDetailService; DI 해주면 됨.
    // 메서드를 따로 구현해야 했지만 지금은 필요없어짐. 스프링시큐리티에서 자동으로 처리


    @Bean
    public AuthenticationManager authenticationManagerBean(
            AuthenticationConfiguration authenticationConfiguration) throws Exception {

        return authenticationConfiguration.getAuthenticationManager();


    }

}