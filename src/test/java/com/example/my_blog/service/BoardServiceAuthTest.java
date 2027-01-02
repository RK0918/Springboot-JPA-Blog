package com.example.my_blog.service;

import com.example.my_blog.dto.BoardLikeResponseDto;
import com.example.my_blog.dto.BoardSaveRequestDto;
import com.example.my_blog.dto.ReplySaveRequestDto;
import com.example.my_blog.model.Board;
import com.example.my_blog.model.BoardLike;
import com.example.my_blog.model.Category;
import com.example.my_blog.model.Notification;
import com.example.my_blog.model.Reply;
import com.example.my_blog.model.RoleType;
import com.example.my_blog.model.User;
import com.example.my_blog.repository.BoardLikeRepository;
import com.example.my_blog.repository.BoardRepository;
import com.example.my_blog.repository.CategoryRepository;
import com.example.my_blog.repository.NotificationRepository;
import com.example.my_blog.repository.ReplyRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BoardServiceAuthTest {

    @Mock
    private BoardRepository boardRepository;

    @Mock
    private ReplyRepository replyRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private BoardLikeRepository boardLikeRepository;

    @Mock
    private NotificationRepository notificationRepository;

    @InjectMocks
    private BoardService boardService;

    @Test
    void 타인의_게시글_삭제시_AccessDeniedException이_발생한다() {
        User owner = User.builder().id(1).username("owner").build();
        Board board = Board.builder().id(10).title("제목").user(owner).build();
        when(boardRepository.findById(10)).thenReturn(Optional.of(board));

        assertThatThrownBy(() -> boardService.deleteBoard(10, 2))
                .isInstanceOf(AccessDeniedException.class);
        verify(boardRepository, never()).delete(any());
    }

    @Test
    void 본인의_게시글은_정상_삭제된다() {
        User owner = User.builder().id(1).username("owner").build();
        Board board = Board.builder().id(10).title("제목").user(owner).build();
        when(boardRepository.findById(10)).thenReturn(Optional.of(board));

        boardService.deleteBoard(10, 1);

        verify(notificationRepository, times(1)).deleteByBoardId(10);
        verify(boardLikeRepository, times(1)).deleteByBoardId(10);
        verify(boardRepository, times(1)).delete(board);
    }

    @Test
    void 타인의_게시글_수정시_AccessDeniedException이_발생한다() {
        User owner = User.builder().id(1).username("owner").build();
        Board board = Board.builder().id(10).title("원본").content("내용").user(owner).build();
        BoardSaveRequestDto request = BoardSaveRequestDto.builder().title("변조").content("해킹").build();
        when(boardRepository.findById(10)).thenReturn(Optional.of(board));

        assertThatThrownBy(() -> boardService.updateBoard(10, request, 2))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(board.getTitle()).isEqualTo("원본");
    }

    @Test
    void 본인의_게시글은_정상_수정된다() {
        User owner = User.builder().id(1).username("owner").build();
        Board board = Board.builder().id(10).title("원본").content("내용").user(owner).build();
        BoardSaveRequestDto request = BoardSaveRequestDto.builder().title("수정됨").content("새 내용").build();
        when(boardRepository.findById(10)).thenReturn(Optional.of(board));

        boardService.updateBoard(10, request, 1);

        assertThat(board.getTitle()).isEqualTo("수정됨");
        assertThat(board.getContent()).isEqualTo("새 내용");
    }

    @Test
    void 타인의_댓글_삭제시_AccessDeniedException이_발생한다() {
        User owner = User.builder().id(1).username("owner").build();
        Reply reply = Reply.builder().id(100).content("댓글").user(owner).build();
        when(replyRepository.findById(100)).thenReturn(Optional.of(reply));

        assertThatThrownBy(() -> boardService.deleteReply(100, 2))
                .isInstanceOf(AccessDeniedException.class);
        verify(replyRepository, never()).delete(any());
    }

    @Test
    void 본인의_댓글은_정상_삭제된다() {
        User owner = User.builder().id(1).username("owner").build();
        Reply reply = Reply.builder().id(100).content("댓글").user(owner).build();
        when(replyRepository.findById(100)).thenReturn(Optional.of(reply));

        boardService.deleteReply(100, 1);

        verify(replyRepository, times(1)).delete(reply);
    }

    @Test
    void 탈퇴한_유저의_게시글_수정이나_삭제시_NPE없이_AccessDeniedException이_발생한다() {
        Board withdrawnBoard = Board.builder().id(20).title("익명 글").content("내용").user(null).build();
        BoardSaveRequestDto request = BoardSaveRequestDto.builder().title("변조").content("변조").build();
        when(boardRepository.findById(20)).thenReturn(Optional.of(withdrawnBoard));

        assertThatThrownBy(() -> boardService.updateBoard(20, request, 1))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> boardService.deleteBoard(20, 1))
                .isInstanceOf(AccessDeniedException.class);
        verify(boardRepository, never()).delete(any());
    }

    @Test
    void 탈퇴한_유저의_댓글_삭제시_NPE없이_AccessDeniedException이_발생한다() {
        Reply withdrawnReply = Reply.builder().id(200).content("익명 댓글").user(null).build();
        when(replyRepository.findById(200)).thenReturn(Optional.of(withdrawnReply));

        assertThatThrownBy(() -> boardService.deleteReply(200, 1))
                .isInstanceOf(AccessDeniedException.class);
        verify(replyRepository, never()).delete(any());
    }

    @Test
    void 일반_유저는_관리자_전용_공지사항_카테고리에_글을_작성할_수_없다() {
        Category notice = Category.builder().id(1).name("공지사항").adminOnly(true).build();
        User normalUser = User.builder().id(2).username("user2").role(RoleType.USER).build();
        BoardSaveRequestDto request = BoardSaveRequestDto.builder().title("공지 사칭").content("내용").categoryId(1).build();
        when(categoryRepository.findById(1)).thenReturn(Optional.of(notice));

        assertThatThrownBy(() -> boardService.createBoard(request, normalUser))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("관리자만 작성할 수 있는 게시판입니다.");
        verify(boardRepository, never()).save(any());
    }

    @Test
    void 관리자는_공지사항에_작성가능하고_일반유저는_일반_카테고리에_작성가능하다() {
        Category notice = Category.builder().id(1).name("공지사항").adminOnly(true).build();
        Category free = Category.builder().id(2).name("자유게시판").adminOnly(false).build();
        User admin = User.builder().id(1).username("admin").role(RoleType.ADMIN).build();
        User normalUser = User.builder().id(2).username("user2").role(RoleType.USER).build();

        BoardSaveRequestDto noticeReq = BoardSaveRequestDto.builder().title("공지").content("내용").categoryId(1).build();
        BoardSaveRequestDto freeReq = BoardSaveRequestDto.builder().title("자유").content("내용").categoryId(2).build();

        when(categoryRepository.findById(1)).thenReturn(Optional.of(notice));
        when(categoryRepository.findById(2)).thenReturn(Optional.of(free));

        boardService.createBoard(noticeReq, admin);
        boardService.createBoard(freeReq, normalUser);

        ArgumentCaptor<Board> captor = ArgumentCaptor.forClass(Board.class);
        verify(boardRepository, times(2)).save(captor.capture());
        List<Board> saved = captor.getAllValues();
        assertThat(saved.get(0).getId()).isZero();
        assertThat(saved.get(0).getCount()).isZero();
        assertThat(saved.get(0).getUser()).isEqualTo(admin);
        assertThat(saved.get(0).getCategory()).isEqualTo(notice);
        assertThat(saved.get(1).getId()).isZero();
        assertThat(saved.get(1).getUser()).isEqualTo(normalUser);
        assertThat(saved.get(1).getCategory()).isEqualTo(free);
    }

    @Test
    void 좋아요_미클릭_상태에서_토글하면_추천이_추가되고_개수가_반환된다() {
        User user = User.builder().id(2).username("liker").build();
        Board board = Board.builder().id(10).title("인기글").build();
        when(boardRepository.findById(10)).thenReturn(Optional.of(board));
        when(boardLikeRepository.findByBoardIdAndUserId(10, 2)).thenReturn(Optional.empty());
        when(boardLikeRepository.countByBoardId(10)).thenReturn(1L);

        BoardLikeResponseDto result = boardService.toggleLike(10, user);

        assertThat(result.isLiked()).isTrue();
        assertThat(result.getLikeCount()).isEqualTo(1L);
        verify(boardLikeRepository, times(1)).save(any(BoardLike.class));
        verify(boardLikeRepository, never()).delete(any());
    }

    @Test
    void 이미_좋아요한_상태에서_토글하면_추천이_취소되고_개수가_감소한다() {
        User user = User.builder().id(2).username("liker").build();
        Board board = Board.builder().id(10).title("인기글").build();
        BoardLike existing = BoardLike.builder().id(99).board(board).user(user).build();
        when(boardRepository.findById(10)).thenReturn(Optional.of(board));
        when(boardLikeRepository.findByBoardIdAndUserId(10, 2)).thenReturn(Optional.of(existing));
        when(boardLikeRepository.countByBoardId(10)).thenReturn(0L);

        BoardLikeResponseDto result = boardService.toggleLike(10, user);

        assertThat(result.isLiked()).isFalse();
        assertThat(result.getLikeCount()).isEqualTo(0L);
        verify(boardLikeRepository, times(1)).delete(existing);
        verify(boardLikeRepository, times(1)).flush();
        verify(boardLikeRepository, never()).save(any());
    }

    @Test
    void 게시글별좋아요수목록은_빈목록이면_조회를_생략하고_집계결과를_맵으로_변환한다() {
        assertThat(boardService.getLikeCountsByBoards(List.of())).isEmpty();
        verify(boardLikeRepository, never()).countGroupByBoardIds(any());

        Board b1 = Board.builder().id(1).build();
        Board b2 = Board.builder().id(2).build();
        when(boardLikeRepository.countGroupByBoardIds(List.of(1, 2)))
                .thenReturn(List.<Object[]>of(new Object[]{1, 5L}));

        Map<Integer, Long> counts = boardService.getLikeCountsByBoards(List.of(b1, b2));
        assertThat(counts).containsEntry(1, 5L).doesNotContainKey(2);
    }

    @Test
    void 카테고리_검색은_검색어가_비면_전체조회하고_제목_제목내용_닉네임_조건으로_분기한다() {
        PageRequest pageable = PageRequest.of(0, 20);
        when(boardRepository.findByCategoryId(2, pageable)).thenReturn(Page.empty());
        when(boardRepository.findByCategoryIdAndTitleContaining(2, "스프링", pageable)).thenReturn(Page.empty());
        when(boardRepository.searchByCategoryIdAndTitleOrContent(2, "도커", pageable)).thenReturn(Page.empty());
        when(boardRepository.searchByCategoryIdAndNickname(2, "코코미", pageable)).thenReturn(Page.empty());

        boardService.searchBoardsByCategory(2, "title", "   ", pageable);
        boardService.searchBoardsByCategory(2, "title", " 스프링 ", pageable);
        boardService.searchBoardsByCategory(2, "titleContent", "도커", pageable);
        boardService.searchBoardsByCategory(2, "nickname", " 코코미 ", pageable);

        verify(boardRepository, times(1)).findByCategoryId(2, pageable);
        verify(boardRepository, times(1)).findByCategoryIdAndTitleContaining(2, "스프링", pageable);
        verify(boardRepository, times(1)).searchByCategoryIdAndTitleOrContent(2, "도커", pageable);
        verify(boardRepository, times(1)).searchByCategoryIdAndNickname(2, "코코미", pageable);
    }

    @Test
    void 통합검색은_검색어가_비면_빈페이지를_반환하고_제목_제목내용_닉네임으로_분기한다() {
        PageRequest pageable = PageRequest.of(0, 20);
        assertThat(boardService.searchAllBoards("title", "  ", pageable).isEmpty()).isTrue();
        verify(boardRepository, never()).findByTitleContaining(any(), any());

        when(boardRepository.findByTitleContaining("공지", pageable)).thenReturn(Page.empty());
        when(boardRepository.searchAllByTitleOrContent("배포", pageable)).thenReturn(Page.empty());
        when(boardRepository.searchAllByNickname("작성자", pageable)).thenReturn(Page.empty());

        boardService.searchAllBoards("title", " 공지 ", pageable);
        boardService.searchAllBoards("titleContent", "배포", pageable);
        boardService.searchAllBoards("nickname", "작성자", pageable);

        verify(boardRepository, times(1)).findByTitleContaining("공지", pageable);
        verify(boardRepository, times(1)).searchAllByTitleOrContent("배포", pageable);
        verify(boardRepository, times(1)).searchAllByNickname("작성자", pageable);
    }

    @Test
    void 구름랜덤인기글은_추천10개이상_후보ID중_최대_3개만_랜덤추출한다() {
        List<Integer> fiveIds = List.of(1, 2, 3, 4, 5);
        when(boardRepository.findBoardIdsWithMinLikes(10)).thenReturn(fiveIds);
        when(boardRepository.findAllById(any())).thenAnswer(inv -> {
            Iterable<Integer> ids = inv.getArgument(0);
            java.util.List<Board> loaded = new java.util.ArrayList<>();
            for (Integer id : ids) {
                loaded.add(Board.builder().id(id).title("글" + id).build());
            }
            return loaded;
        });

        List<Board> picked = boardService.getRandomPopularBoards(10, 3);

        assertThat(picked).hasSize(3);
        assertThat(picked).doesNotHaveDuplicates();
    }

    @Test
    void 타인이_내_게시글에_댓글을_달면_알림이_생성되고_본인_댓글은_생성되지_않는다() {
        User author = User.builder().id(1).username("author1").nickname("작성자").build();
        Board board = Board.builder().id(10).title("테스트 글").user(author).build();
        when(boardRepository.findById(10)).thenReturn(Optional.of(board));
        when(replyRepository.mSave(anyInt(), eq(10), anyString(), any(Timestamp.class))).thenReturn(1);

        // 타인(2)이 댓글 작성 → 알림 생성 (JVM Timestamp 전달 검증)
        boardService.createReply(new ReplySaveRequestDto(2, 10, "잘 봤어요"), "방문자");
        verify(replyRepository, times(1)).mSave(eq(2), eq(10), eq("잘 봤어요"), any(Timestamp.class));
        verify(notificationRepository, times(1)).save(any(Notification.class));

        // 본인(1)이 댓글 작성 → 추가 알림 미생성
        boardService.createReply(new ReplySaveRequestDto(1, 10, "자문자답"), "작성자");
        verify(notificationRepository, times(1)).save(any(Notification.class));
    }

    @Test
    void 게시글_추천이_10개에_도달하면_작성자에게_1회만_돌파_알림이_생성된다() {
        User author = User.builder().id(1).username("author1").build();
        User liker10 = User.builder().id(10).username("liker10").build();
        User liker11 = User.builder().id(11).username("liker11").build();
        Board board = Board.builder().id(55).title("인기 폭발 글").user(author).build();

        when(boardRepository.findById(55)).thenReturn(Optional.of(board));
        when(boardLikeRepository.findByBoardIdAndUserId(55, 10)).thenReturn(Optional.empty());
        when(boardLikeRepository.countByBoardId(55)).thenReturn(10L);
        when(notificationRepository.existsByBoardIdAndType(55, "POPULAR_10")).thenReturn(false);

        boardService.toggleLike(55, liker10);
        verify(notificationRepository, times(1)).save(any(Notification.class));

        // 이미 POPULAR_10 알림이 존재하는 상태에서 11번째 추천 → 중복 알림 없음
        when(boardLikeRepository.findByBoardIdAndUserId(55, 11)).thenReturn(Optional.empty());
        when(boardLikeRepository.countByBoardId(55)).thenReturn(11L);
        when(notificationRepository.existsByBoardIdAndType(55, "POPULAR_10")).thenReturn(true);

        boardService.toggleLike(55, liker11);
        verify(notificationRepository, times(1)).save(any(Notification.class));
    }

    @Test
    void 공지사항에는_댓글을_작성할_수_없으며_AccessDeniedException이_발생한다() {
        Category notice = Category.builder().id(1).name("공지사항").adminOnly(true).build();
        Board noticeBoard = Board.builder().id(30).title("중요 공지").category(notice).build();
        when(boardRepository.findById(30)).thenReturn(Optional.of(noticeBoard));

        assertThatThrownBy(() -> boardService.createReply(new ReplySaveRequestDto(2, 30, "댓글 시도"), "방문자"))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("공지사항에는 댓글을 작성할 수 없습니다.");
        verify(replyRepository, never()).mSave(anyInt(), anyInt(), anyString(), any());
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void 공지사항에는_추천을_할_수_없으며_AccessDeniedException이_발생한다() {
        Category notice = Category.builder().id(1).name("공지사항").adminOnly(true).build();
        Board noticeBoard = Board.builder().id(31).title("공지").category(notice).build();
        User user = User.builder().id(2).username("liker").build();
        when(boardRepository.findById(31)).thenReturn(Optional.of(noticeBoard));

        assertThatThrownBy(() -> boardService.toggleLike(31, user))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("공지사항에는 추천할 수 없습니다.");
        verify(boardLikeRepository, never()).save(any());
        verify(boardLikeRepository, never()).delete(any());
    }

    @Test
    void 공지사항_글쓰기와_수정시_분류값이_정규화되고_일반글은_null이_유지된다() {
        Category notice = Category.builder().id(1).name("공지사항").adminOnly(true).build();
        Category free = Category.builder().id(2).name("자유게시판").adminOnly(false).build();
        User admin = User.builder().id(1).username("admin").role(RoleType.ADMIN).build();
        User user = User.builder().id(2).username("user2").role(RoleType.USER).build();

        when(categoryRepository.findById(1)).thenReturn(Optional.of(notice));
        when(categoryRepository.findById(2)).thenReturn(Optional.of(free));

        BoardSaveRequestDto urgentNotice = BoardSaveRequestDto.builder().title("긴급").content("내용").categoryId(1).noticeType("긴급 공지").build();
        BoardSaveRequestDto tamperedNotice = BoardSaveRequestDto.builder().title("일반공지").content("내용").categoryId(1).noticeType("임의분류").build();
        BoardSaveRequestDto spoofedFree = BoardSaveRequestDto.builder().title("자유글").content("내용").categoryId(2).noticeType("긴급 공지").build();

        boardService.createBoard(urgentNotice, admin);
        boardService.createBoard(tamperedNotice, admin);
        boardService.createBoard(spoofedFree, user);

        ArgumentCaptor<Board> captor = ArgumentCaptor.forClass(Board.class);
        verify(boardRepository, times(3)).save(captor.capture());
        List<Board> saved = captor.getAllValues();
        assertThat(saved.get(0).getNoticeType()).isEqualTo("긴급 공지");
        assertThat(saved.get(1).getNoticeType()).isEqualTo("알림");
        assertThat(saved.get(2).getNoticeType()).isNull();

        // 공지 수정 시 분류 변경 검증
        Board persistedNotice = Board.builder().id(77).title("원본").content("원본").user(admin).category(notice).noticeType("알림").build();
        when(boardRepository.findById(77)).thenReturn(Optional.of(persistedNotice));

        BoardSaveRequestDto updateReq = BoardSaveRequestDto.builder().title("수정됨").content("내용").categoryId(1).noticeType("긴급 공지").build();
        boardService.updateBoard(77, updateReq, 1);

        assertThat(persistedNotice.getNoticeType()).isEqualTo("긴급 공지");
    }

    @Test
    void 공지목록검색은_분류와_검색조건을_정규화해_정렬없는_Pageable로_조회한다() {
        PageRequest sortedPageable = PageRequest.of(0, 20, org.springframework.data.domain.Sort.by("id").descending());
        PageRequest expectedUnsorted = PageRequest.of(0, 20);
        when(boardRepository.searchNotices(1, "긴급 공지", "nickname", "관리자", expectedUnsorted)).thenReturn(Page.empty());
        when(boardRepository.searchNotices(1, "", "title", "", expectedUnsorted)).thenReturn(Page.empty());

        boardService.searchNotices(1, "긴급 공지", "nickname", " 관리자 ", sortedPageable);
        boardService.searchNotices(1, "잘못된분류", "unknown", null, sortedPageable);

        verify(boardRepository, times(1)).searchNotices(1, "긴급 공지", "nickname", "관리자", expectedUnsorted);
        verify(boardRepository, times(1)).searchNotices(1, "", "title", "", expectedUnsorted);
    }

    @Test
    void 게시글_작성과_수정시_본문의_XSS_스크립트가_자동_제거되어_저장된다() {
        Category free = Category.builder().id(2).name("자유게시판").adminOnly(false).build();
        User user = User.builder().id(1).username("user1").role(RoleType.USER).build();
        when(categoryRepository.findById(2)).thenReturn(Optional.of(free));

        BoardSaveRequestDto newBoard = BoardSaveRequestDto.builder()
                .title("테스트")
                .content("<p>안전</p><script>alert('xss')</script><img src=\"https://pub-test.r2.dev/a.png\" onerror=\"hack()\">")
                .categoryId(2)
                .build();
        boardService.createBoard(newBoard, user);

        ArgumentCaptor<Board> captor = ArgumentCaptor.forClass(Board.class);
        verify(boardRepository, times(1)).save(captor.capture());
        assertThat(captor.getValue().getContent())
                .contains("<p>안전</p>")
                .contains("https://pub-test.r2.dev/a.png")
                .doesNotContain("<script")
                .doesNotContain("onerror");

        Board persisted = Board.builder().id(88).title("원본").content("<p>원본</p>").user(user).category(free).build();
        when(boardRepository.findById(88)).thenReturn(Optional.of(persisted));

        BoardSaveRequestDto updateReq = BoardSaveRequestDto.builder()
                .title("수정")
                .content("<p>수정됨</p><iframe src=\"https://evil.com\"></iframe>")
                .build();
        boardService.updateBoard(88, updateReq, 1);

        assertThat(persisted.getContent())
                .contains("<p>수정됨</p>")
                .doesNotContain("<iframe");
    }
}
