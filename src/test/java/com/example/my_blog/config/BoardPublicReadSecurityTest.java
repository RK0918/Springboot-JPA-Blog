package com.example.my_blog.config;

import com.example.my_blog.controller.BoardController;
import com.example.my_blog.model.Board;
import com.example.my_blog.model.Category;
import com.example.my_blog.model.Reply;
import com.example.my_blog.model.User;
import com.example.my_blog.service.BoardService;
import com.example.my_blog.util.ViewCountGuard;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(BoardController.class)
@Import({SecurityConfig.class, ViewCountGuard.class})
class BoardPublicReadSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BoardService boardService;

    @Test
    void 비로그인_사용자는_게시글_상세조회가_가능하고_detail_렌더링에_성공한다() throws Exception {
        User author = User.builder().id(1).username("writer").nickname("작성자닉").build();
        Reply reply = Reply.builder()
                .id(10)
                .content("댓글 테스트")
                .user(author)
                .createDate(new Timestamp(System.currentTimeMillis()))
                .build();
        Board board = Board.builder()
                .id(1)
                .title("공개 게시글")
                .content("<p>본문 내용</p>")
                .user(author)
                .replys(List.of(reply))
                .build();

        when(boardService.getBoardDetail(1)).thenReturn(board);

        mockMvc.perform(get("/board/1"))
                .andExpect(status().isOk())
                .andExpect(view().name("board/detail"));
    }

    @Test
    void 비로그인_사용자는_글쓰기_및_수정_화면에_접근할_수_없다() throws Exception {
        mockMvc.perform(get("/board/saveForm"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/auth/loginForm"));

        mockMvc.perform(get("/board/1/updateForm"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/auth/loginForm"));
    }

    @Test
    void 비로그인_사용자도_게시판_목록과_개별_카테고리_및_인기글_페이지에_접근할_수_있다() throws Exception {
        when(boardService.getAllCategories()).thenReturn(List.of());
        when(boardService.getRandomPopularBoards(10, 3)).thenReturn(List.of());
        when(boardService.getLatestBoardsByCategory(any())).thenReturn(Map.of());
        when(boardService.getCategory(2)).thenReturn(Category.builder().id(2).name("자유게시판").adminOnly(false).build());
        when(boardService.searchBoardsByCategory(eq(2), any(), any(), any(Pageable.class))).thenReturn(Page.empty());
        when(boardService.searchAllBoards(any(), any(), any(Pageable.class))).thenReturn(Page.empty());
        when(boardService.getPopularBoardsByCategory(eq(2), any(Pageable.class))).thenReturn(Page.empty());
        when(boardService.getLikeCountsByBoards(any())).thenReturn(Map.of());
        when(boardService.getReplyCountsByBoards(any())).thenReturn(Map.of());

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("index"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"_csrf\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("추천 10개 이상을 받은 게시글이 아직 없습니다."))));

        mockMvc.perform(get("/boards"))
                .andExpect(status().isOk())
                .andExpect(view().name("board/categories"));

        mockMvc.perform(get("/board/search").param("searchType", "nickname").param("keyword", "코코미"))
                .andExpect(status().isOk())
                .andExpect(view().name("board/search"));

        mockMvc.perform(get("/board/category/2").param("searchType", "nickname").param("keyword", "테스트"))
                .andExpect(status().isOk())
                .andExpect(view().name("board/category"));

        mockMvc.perform(get("/board/category/2/popular"))
                .andExpect(status().isOk())
                .andExpect(view().name("board/popular"));
    }

    @Test
    void 비로그인_사용자는_게시글_추천_및_알림_API를_호출할_수_없다() throws Exception {
        mockMvc.perform(post("/api/board/1/like").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/auth/loginForm"));

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/auth/loginForm"));

        mockMvc.perform(post("/api/media/presign")
                        .with(csrf())
                        .contentType("application/json")
                        .content("{\"fileName\":\"a.gif\",\"contentType\":\"image/gif\",\"fileSize\":1024}"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/auth/loginForm"));
    }

    @Test
    void 삭제되었거나_없는_게시글로_접근하면_JSON이_아니라_notFound_안내화면을_반환한다() throws Exception {
        when(boardService.getBoardDetail(999))
                .thenThrow(new IllegalArgumentException("삭제되었거나 존재하지 않는 게시글입니다."));

        mockMvc.perform(get("/board/999"))
                .andExpect(status().isNotFound())
                .andExpect(view().name("board/notFound"))
                .andExpect(model().attribute("message", "삭제되었거나 존재하지 않는 게시글입니다."));
    }

    @Test
    void 공지사항_카테고리의_인기글_주소로_접근하면_공지목록으로_리다이렉트된다() throws Exception {
        when(boardService.getCategory(1))
                .thenReturn(Category.builder().id(1).name("공지사항").adminOnly(true).build());

        mockMvc.perform(get("/board/category/1/popular"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/board/category/1"));
    }

    @Test
    void 공지사항_카테고리_접근시_분류와_검색조건으로_notice_전용_화면을_렌더링한다() throws Exception {
        Category notice = Category.builder().id(1).name("공지사항").adminOnly(true).build();
        User admin = User.builder().id(1).username("admin").nickname("관리자").build();
        Board urgent = Board.builder()
                .id(100)
                .title("긴급 서버 점검 안내")
                .category(notice)
                .noticeType("긴급 공지")
                .user(admin)
                .count(42)
                .createDate(new Timestamp(System.currentTimeMillis()))
                .build();

        when(boardService.getCategory(1)).thenReturn(notice);
        when(boardService.searchNotices(eq(1), eq("긴급 공지"), eq("title"), eq("점검"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(urgent)));
        when(boardService.getLatestNoticeId(1)).thenReturn(100);

        mockMvc.perform(get("/board/category/1")
                        .param("noticeType", "긴급 공지")
                        .param("searchType", "title")
                        .param("keyword", "점검"))
                .andExpect(status().isOk())
                .andExpect(view().name("board/notice"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("[긴급 공지]")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("긴급 서버 점검 안내")));
    }

    @Test
    void 공지사항_상세보기에서는_추천버튼과_댓글영역과_안내문구가_모두_숨겨진다() throws Exception {
        Category notice = Category.builder().id(1).name("공지사항").adminOnly(true).build();
        User admin = User.builder().id(1).username("admin").nickname("관리자").build();
        Board noticeBoard = Board.builder()
                .id(10)
                .title("서비스 업데이트 알림")
                .content("<p>공지 본문</p>")
                .category(notice)
                .noticeType("알림")
                .user(admin)
                .createDate(new Timestamp(System.currentTimeMillis()))
                .build();

        when(boardService.getBoardDetail(10)).thenReturn(noticeBoard);

        mockMvc.perform(get("/board/10"))
                .andExpect(status().isOk())
                .andExpect(view().name("board/detail"))
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("cocomi_viewed=10")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("[알림]")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("조회수 1")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("detail-header-like-count"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("btn-board-like"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("공지사항에는 댓글을 작성할 수 없습니다."))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("reply-section"))));
        verify(boardService, times(1)).increaseViewCount(10);

        // 24시간 내 동일 게시글 재조회(쿠키 보유) 시 조회수가 중복 증가하지 않음을 검증
        mockMvc.perform(get("/board/10").cookie(new Cookie(ViewCountGuard.COOKIE_NAME, "10")))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Set-Cookie"));
        verify(boardService, times(1)).increaseViewCount(10);
    }

    @Test
    void 삭제된_더미_및_테스트_엔드포인트는_비로그인_허용_목록에서_제거되어_접근이_차단된다() throws Exception {
        mockMvc.perform(get("/dummy/users"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/auth/loginForm"));

        mockMvc.perform(get("/dummy/user/1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/auth/loginForm"));

        mockMvc.perform(post("/dummy/join").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/auth/loginForm"));
    }
}
