package com.example.my_blog.config;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.controller.api.BoardApiController;
import com.example.my_blog.dto.BoardSaveRequestDto;
import com.example.my_blog.model.RoleType;
import com.example.my_blog.model.User;
import com.example.my_blog.service.BoardService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BoardApiController.class)
@Import(SecurityConfig.class)
class BoardApiDtoAndUserSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private BoardService boardService;

    @Test
    void 게시글_작성_API는_DTO에_없는_id_count_user_위변조_필드를_무시하고_허용된_필드와_인증_유저만_전달한다() throws Exception {
        User loginUser = User.builder()
                .id(7)
                .username("realuser")
                .nickname("진짜유저")
                .password("$2a$10$secretHashValue")
                .email("real@test.com")
                .role(RoleType.USER)
                .build();

        String tamperedPayload = """
                {
                  "id": 999,
                  "count": 10000,
                  "user": { "id": 1, "username": "admin" },
                  "title": "정상 제목",
                  "content": "<p>본문</p>",
                  "categoryId": 2,
                  "noticeType": "긴급 공지"
                }
                """;

        mockMvc.perform(post("/api/board")
                        .with(user(new PrincipalDetail(loginUser)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tamperedPayload))
                .andExpect(status().isOk());

        ArgumentCaptor<BoardSaveRequestDto> captor = ArgumentCaptor.forClass(BoardSaveRequestDto.class);
        verify(boardService).createBoard(captor.capture(), eq(loginUser));

        BoardSaveRequestDto captured = captor.getValue();
        assertThat(captured.getTitle()).isEqualTo("정상 제목");
        assertThat(captured.getContent()).isEqualTo("<p>본문</p>");
        assertThat(captured.getCategoryId()).isEqualTo(2);
        assertThat(captured.getNoticeType()).isEqualTo("긴급 공지");
    }

    @Test
    void User_엔티티는_toString과_JSON_직렬화에서_비밀번호를_노출하지_않는다() throws Exception {
        User u = User.builder()
                .id(1)
                .username("tester1")
                .nickname("테스터")
                .password("$2a$10$superSecretBcryptHash")
                .email("tester@test.com")
                .role(RoleType.USER)
                .build();

        assertThat(u.toString()).doesNotContain("superSecretBcryptHash");
        String json = objectMapper.writeValueAsString(u);
        assertThat(json).doesNotContain("password").doesNotContain("superSecretBcryptHash");
    }
}
