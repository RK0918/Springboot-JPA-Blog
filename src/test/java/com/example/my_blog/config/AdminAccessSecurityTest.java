package com.example.my_blog.config;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.controller.AdminController;
import com.example.my_blog.controller.api.AdminApiController;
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

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({AdminController.class, AdminApiController.class})
@Import(SecurityConfig.class)
class AdminAccessSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminService adminService;

    @MockitoBean
    private ReportService reportService;

    private MockHttpSession sessionFor(RoleType role) {
        User user = User.builder().id(1).username("tester").nickname("테스터").role(role).build();
        PrincipalDetail principal = new PrincipalDetail(user);
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(auth));
        return session;
    }

    @Test
    void 비로그인_사용자는_관리자_페이지에_접근하면_로그인화면으로_리다이렉트된다() throws Exception {
        mockMvc.perform(get("/admin"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/auth/loginForm"));
    }

    @Test
    void 일반_USER는_관리자_페이지와_관리자_API에_403_차단된다() throws Exception {
        MockHttpSession userSession = sessionFor(RoleType.USER);

        mockMvc.perform(get("/admin").session(userSession))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/admin/boards/1").session(userSession).with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/categories")
                        .session(userSession)
                        .with(csrf())
                        .contentType("application/json")
                        .content("{\"name\":\"해킹\",\"adminOnly\":false}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void ADMIN_권한_사용자는_관리자_대시보드와_삭제_API에_정상_접근한다() throws Exception {
        MockHttpSession adminSession = sessionFor(RoleType.ADMIN);
        when(adminService.getAllCategories()).thenReturn(List.of());
        when(adminService.getAllUsers()).thenReturn(List.of());
        when(adminService.getAllBoards()).thenReturn(List.of());
        when(adminService.getAllReplies()).thenReturn(List.of());
        when(reportService.getAllReportsForAdmin()).thenReturn(List.of());
        when(reportService.countPendingReports()).thenReturn(0L);

        mockMvc.perform(get("/admin").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/dashboard"));

        // CSRF 토큰 누락 시 ADMIN 세션이어도 403 차단
        mockMvc.perform(delete("/api/admin/boards/1").session(adminSession))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/admin/boards/1").session(adminSession).with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/admin/categories")
                        .session(adminSession)
                        .with(csrf())
                        .contentType("application/json")
                        .content("{\"name\":\"자유게시판\",\"adminOnly\":false}"))
                .andExpect(status().isOk());
    }
}
