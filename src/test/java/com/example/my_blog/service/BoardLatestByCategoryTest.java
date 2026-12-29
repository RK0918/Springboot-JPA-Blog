package com.example.my_blog.service;

import com.example.my_blog.model.Board;
import com.example.my_blog.model.Category;
import com.example.my_blog.repository.BoardLikeRepository;
import com.example.my_blog.repository.BoardRepository;
import com.example.my_blog.repository.CategoryRepository;
import com.example.my_blog.repository.NotificationRepository;
import com.example.my_blog.repository.ReplyRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BoardLatestByCategoryTest {

    @Mock private BoardRepository boardRepository;
    @Mock private ReplyRepository replyRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private BoardLikeRepository boardLikeRepository;
    @Mock private NotificationRepository notificationRepository;

    @InjectMocks
    private BoardService boardService;

    @Test
    @DisplayName("카테고리 목록이 비어 있으면 DB를 조회하지 않고 빈 맵을 반환한다")
    void emptyCategoriesSkipsQuery() {
        assertThat(boardService.getLatestBoardsByCategory(List.of())).isEmpty();
        assertThat(boardService.getLatestBoardsByCategory(null)).isEmpty();
        verifyNoInteractions(boardRepository);
    }

    @Test
    @DisplayName("다중 카테고리의 최신글을 1회 배치 쿼리로 조회해 카테고리 순서를 유지해 묶는다")
    void batchesAllCategoriesIntoSingleQuery() {
        Category free = Category.builder().id(2).name("자유게시판").build();
        Category anime = Category.builder().id(3).name("애니메이션").build();
        Category emptyCat = Category.builder().id(4).name("만화").build();

        Board b3 = Board.builder().id(30).title("자유2").category(free).build();
        Board b2 = Board.builder().id(20).title("애니1").category(anime).build();
        Board b1 = Board.builder().id(10).title("자유1").category(free).build();

        when(boardRepository.findTop5ByCategoryIds(List.of(2, 3, 4))).thenReturn(List.of(b3, b2, b1));

        Map<Integer, List<Board>> result = boardService.getLatestBoardsByCategory(List.of(free, anime, emptyCat));

        verify(boardRepository).findTop5ByCategoryIds(List.of(2, 3, 4));
        assertThat(result.keySet()).containsExactly(2, 3, 4);
        assertThat(result.get(2)).extracting(Board::getId).containsExactly(30, 10);
        assertThat(result.get(3)).extracting(Board::getId).containsExactly(20);
        assertThat(result.get(4)).isEmpty();
    }

    @Test
    @DisplayName("추천 10+ 글이 없으면 최근 7일 추천 1+ 인기글로 폴백하고, 그마저 없으면 빈 목록을 반환한다")
    void popularBoardsFallbackToRecentSevenDays() {
        Board recentHot = Board.builder().id(50).title("최근 인기글").build();
        when(boardRepository.findBoardIdsWithMinLikes(10)).thenReturn(List.of());
        when(boardRepository.findRecentPopularBoards(any(Timestamp.class), any())).thenReturn(List.of(recentHot));

        List<Board> fallback = boardService.getRandomPopularBoards(10, 3);
        assertThat(fallback).extracting(Board::getId).containsExactly(50);

        when(boardRepository.findRecentPopularBoards(any(Timestamp.class), any())).thenReturn(List.of());
        assertThat(boardService.getRandomPopularBoards(10, 3)).isEmpty();
    }

    @Test
    @DisplayName("목록 댓글 수는 1회 배치 쿼리로 일괄 집계하고 빈 목록은 DB 조회를 생략한다")
    void batchesReplyCountsByBoardIds() {
        assertThat(boardService.getReplyCountsByBoards(List.of())).isEmpty();
        verifyNoInteractions(replyRepository);

        Board b1 = Board.builder().id(10).build();
        Board b2 = Board.builder().id(20).build();
        when(replyRepository.countGroupByBoardIds(List.of(10, 20)))
                .thenReturn(List.<Object[]>of(new Object[]{10, 3L}));

        Map<Integer, Long> counts = boardService.getReplyCountsByBoards(List.of(b1, b2, b1));
        verify(replyRepository).countGroupByBoardIds(List.of(10, 20));
        assertThat(counts).containsEntry(10, 3L).doesNotContainKey(20);
    }
}
