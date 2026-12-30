package com.example.my_blog.config;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.controller.api.AdminApiController;
import com.example.my_blog.controller.api.ReportApiController;
import com.example.my_blog.model.RoleType;
import com.example.my_blog.model.User;
import com.example.my_blog.service.AdminService;
import com.example.my_blog.service.ReportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({ReportApiController.class, AdminApiController.class})
@Import(SecurityConfig.class)
class ReportSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReportService reportService;

    @MockitoBean
    private AdminService adminService;

    private MockHttpSession sessionFor(int id, RoleType role) {
        User user = User.builder().id(id).username("u" + id).nickname("유저" + id).role(role).build();
        PrincipalDetail principal = new PrincipalDetail(user);
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(auth));
        return session;
    }

    @Test
    void 비로그인_또는_CSRF_토큰_누락_신고_요청은_차단되고_정상_회원은_접수된다() throws Exception {
        String body = "{\"targetType\":\"BOARD\",\"targetId\":10,\"reason\":\"SPAM\",\"detail\":\"광고\"}";

        // 비로그인 -> 로그인 리다이렉트
        mockMvc.perform(post("/api/reports").with(csrf()).contentType("application/json").content(body))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/auth/loginForm"));

        MockHttpSession userSession = sessionFor(1, RoleType.USER);

        // 로그인 + CSRF 누락 -> 403
        mockMvc.perform(post("/api/reports").session(userSession).contentType("application/json").content(body))
                .andExpect(status().isForbidden());

        // 로그인 + CSRF 포함 -> 200
        mockMvc.perform(post("/api/reports").session(userSession).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200));

        verify(reportService).createReport(eq(1), any());
    }

    @Test
    void 관리자_신고_처리_API는_일반_USER를_403_차단하고_ADMIN_CSRF_요청만_허용한다() throws Exception {
        MockHttpSession userSession = sessionFor(1, RoleType.USER);
        MockHttpSession adminSession = sessionFor(99, RoleType.ADMIN);

        mockMvc.perform(post("/api/admin/reports/5/resolve?deleteTarget=true").session(userSession).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/reports/5/dismiss").session(userSession).with(csrf()))
                .andExpect(status().isForbidden());

        // ADMIN이어도 CSRF 누락 시 403
        mockMvc.perform(post("/api/admin/reports/5/resolve").session(adminSession))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/reports/5/resolve?deleteTarget=true").session(adminSession).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200));
        mockMvc.perform(post("/api/admin/reports/6/dismiss").session(adminSession).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200));

        verify(reportService).resolveReport(5, 99, true);
        verify(reportService).dismissReport(6, 99);
    }
}
