package com.example.my_blog.config;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.controller.MessageController;
import com.example.my_blog.controller.api.MessageApiController;
import com.example.my_blog.dto.MessageDto;
import com.example.my_blog.dto.MessageThreadDto;
import com.example.my_blog.model.RoleType;
import com.example.my_blog.model.User;
import com.example.my_blog.service.MessageService;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({MessageController.class, MessageApiController.class})
@Import(SecurityConfig.class)
class MessageSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MessageService messageService;

    private MockHttpSession sessionFor(int id, String nickname) {
        User user = User.builder().id(id).username("user" + id).nickname(nickname).role(RoleType.USER).build();
        PrincipalDetail principal = new PrincipalDetail(user);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()))
        );
        return session;
    }

    @Test
    void 비로그인_사용자는_쪽지함과_쪽지_API에_접근할_수_없다() throws Exception {
        mockMvc.perform(get("/messages"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/auth/loginForm"));

        mockMvc.perform(get("/api/messages/received"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/auth/loginForm"));

        mockMvc.perform(post("/api/messages")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"receiverNickname\":\"코코미\",\"content\":\"안녕\"}"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/auth/loginForm"));
    }

    @Test
    void 로그인_사용자는_쪽지함_조회_발송_삭제가_가능하고_타인쪽지_열람은_403_차단된다() throws Exception {
        MockHttpSession session = sessionFor(1, "유저1");
        MessageDto sample = MessageDto.builder()
                .id(10)
                .senderId(2)
                .senderName("코코미")
                .receiverId(1)
                .receiverName("유저1")
                .content("반가워요")
                .checked(false)
                .canReply(true)
                .createDate("2026.12.29 01:05")
                .build();

        mockMvc.perform(get("/messages").param("tab", "compose").param("to", "코코미").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("message/inbox"))
                .andExpect(content().string(Matchers.containsString("data-initial-tab=\"compose\"")))
                .andExpect(content().string(Matchers.containsString("data-initial-to=\"코코미\"")));

        when(messageService.getReceived(eq(1), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(sample)));
        when(messageService.getUnreadCount(1)).thenReturn(1L);
        mockMvc.perform(get("/api/messages/received").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1))
                .andExpect(jsonPath("$.data.items[0].senderName").value("코코미"));

        // CSRF 토큰 누락 시 로그인 세션이어도 403 차단
        mockMvc.perform(post("/api/messages")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"receiverNickname\":\"코코미\",\"content\":\"안녕하세요\"}"))
                .andExpect(status().isForbidden());

        when(messageService.send(1, "코코미", "안녕하세요")).thenReturn(sample);
        mockMvc.perform(post("/api/messages")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"receiverNickname\":\"코코미\",\"content\":\"안녕하세요\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(10));

        mockMvc.perform(delete("/api/messages/10").session(session).with(csrf()))
                .andExpect(status().isOk());
        verify(messageService).deleteMessage(10, 1);

        when(messageService.readMessage(99, 1)).thenThrow(new AccessDeniedException("쪽지를 열람할 권한이 없습니다."));
        mockMvc.perform(get("/api/messages/99").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // 스레드 묶음 목록 및 구름메시지 전용 대화방 페이지·증분 API 검증
        when(messageService.resolvePeerName(2)).thenReturn("미츠하");
        mockMvc.perform(get("/messages/thread/2").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("message/thread"))
                .andExpect(content().string(Matchers.containsString("미츠하")))
                .andExpect(content().string(Matchers.containsString("님에게 날아온 구름메시지")));

        // 자기 자신 대화방 접근 시 목록으로 리다이렉트
        mockMvc.perform(get("/messages/thread/1").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/messages"));

        MessageThreadDto threadDto = MessageThreadDto.builder()
                .peerId(2).peerName("미츠하").lastContent("즐추").lastDate("02-17 21:24").unreadCount(1).totalCount(5).build();
        when(messageService.getThreads(1)).thenReturn(List.of(threadDto));
        mockMvc.perform(get("/api/messages/threads").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.threads[0].peerName").value("미츠하"))
                .andExpect(jsonPath("$.data.threads[0].totalCount").value(5));

        when(messageService.getThreadDetail(1, 2, 0))
                .thenReturn(Map.of("peerId", 2, "peerName", "미츠하", "canSend", true, "messages", List.of(sample), "lastReadSentId", 0, "unreadCount", 0));
        mockMvc.perform(get("/api/messages/thread/2").param("afterId", "0").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.messages[0].content").value("반가워요"));

        when(messageService.sendToPeer(1, 2, "추즐")).thenReturn(sample);
        mockMvc.perform(post("/api/messages/thread/2")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"추즐\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(10));
    }
}
