package com.example.my_blog.service;

import com.example.my_blog.dto.BoardLikeResponseDto;
import com.example.my_blog.dto.BoardSaveRequestDto;
import com.example.my_blog.dto.NotificationDto;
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
import com.example.my_blog.util.HtmlSanitizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class BoardService {

    public static final String NOTICE_TYPE_NORMAL = "알림";
    public static final String NOTICE_TYPE_URGENT = "긴급 공지";

    private static final String NOTIFY_TYPE_REPLY = "REPLY";
    private static final String NOTIFY_TYPE_POPULAR_10 = "POPULAR_10";
    private static final long POPULAR_NOTIFY_THRESHOLD = 10L;

    private final BoardRepository boardRepository;
    private final ReplyRepository replyRepository;
    private final CategoryRepository categoryRepository;
    private final BoardLikeRepository boardLikeRepository;
    private final NotificationRepository notificationRepository;

    @Transactional
    public void createBoard(BoardSaveRequestDto request, User user) {
        if (request == null || request.getCategoryId() == null || request.getCategoryId() <= 0) {
            throw new IllegalArgumentException("카테고리를 선택해주세요.");
        }
        String title = (request.getTitle() == null) ? "" : request.getTitle().trim();
        if (title.isEmpty()) {
            throw new IllegalArgumentException("제목을 입력해주세요.");
        }
        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 카테고리입니다."));
        if (category.isAdminOnly() && user.getRole() != RoleType.ADMIN) {
            throw new AccessDeniedException("관리자만 작성할 수 있는 게시판입니다.");
        }

        // 항상 새 Board 엔티티를 생성해 클라이언트 id 주입에 의한 덮어쓰기(merge)를 차단
        Board board = Board.builder()
                .title(title)
                .content(HtmlSanitizer.sanitize(request.getContent()))
                .category(category)
                .noticeType(normalizeNoticeType(category, request.getNoticeType()))
                .count(0)
                .user(user)
                .build();
        boardRepository.save(board);
    }

    private String normalizeNoticeType(Category category, String rawNoticeType) {
        if (category == null || !category.isAdminOnly()) {
            return null;
        }
        return NOTICE_TYPE_URGENT.equals(rawNoticeType) ? NOTICE_TYPE_URGENT : NOTICE_TYPE_NORMAL;
    }

    @Transactional(readOnly = true)
    public List<Category> getAllCategories() {
        return categoryRepository.findAllByOrderByAdminOnlyDescIdAsc();
    }

    @Transactional(readOnly = true)
    public Category getCategory(int categoryId) {
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 게시판입니다."));
    }

    @Transactional(readOnly = true)
    public Map<Integer, List<Board>> getLatestBoardsByCategory(List<Category> categories) {
        Map<Integer, List<Board>> result = new LinkedHashMap<>();
        if (categories == null || categories.isEmpty()) {
            return result;
        }
        List<Integer> categoryIds = new ArrayList<>(categories.size());
        for (Category category : categories) {
            result.put(category.getId(), new ArrayList<>());
            categoryIds.add(category.getId());
        }
        for (Board board : boardRepository.findTop5ByCategoryIds(categoryIds)) {
            if (board.getCategory() != null) {
                List<Board> bucket = result.get(board.getCategory().getId());
                if (bucket != null) {
                    bucket.add(board);
                }
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Integer getLatestNoticeId(Integer noticeCategoryId) {
        if (noticeCategoryId == null) {
            return null;
        }
        return boardRepository.findTop1ByCategoryIdOrderByIdDesc(noticeCategoryId)
                .map(Board::getId)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public List<Category> getWritableCategories(User user) {
        List<Category> all = categoryRepository.findAllByOrderByAdminOnlyDescIdAsc();
        if (user != null && user.getRole() == RoleType.ADMIN) {
            return all;
        }
        return all.stream().filter(c -> !c.isAdminOnly()).toList();
    }

    @Transactional(readOnly = true)
    public Page<Board> getBoards(Pageable pageable) {
        return boardRepository.findAll(pageable);
    }

    @Transactional(readOnly = true)
    public Page<Board> getBoardsByCategory(int categoryId, Pageable pageable) {
        return boardRepository.findByCategoryId(categoryId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Board> searchBoardsByCategory(int categoryId, String searchType, String keyword, Pageable pageable) {
        String trimmed = (keyword == null) ? "" : keyword.trim();
        if (trimmed.isEmpty()) {
            return boardRepository.findByCategoryId(categoryId, pageable);
        }
        if ("titleContent".equals(searchType)) {
            return boardRepository.searchByCategoryIdAndTitleOrContent(categoryId, trimmed, pageable);
        }
        if ("nickname".equals(searchType)) {
            return boardRepository.searchByCategoryIdAndNickname(categoryId, trimmed, pageable);
        }
        return boardRepository.findByCategoryIdAndTitleContaining(categoryId, trimmed, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Board> searchNotices(int categoryId, String noticeType, String searchType, String keyword, Pageable pageable) {
        String normalizedNoticeType = (NOTICE_TYPE_NORMAL.equals(noticeType) || NOTICE_TYPE_URGENT.equals(noticeType))
                ? noticeType : "";
        String normalizedSearchType = ("titleContent".equals(searchType) || "nickname".equals(searchType))
                ? searchType : "title";
        String trimmed = (keyword == null) ? "" : keyword.trim();
        // JPQL 자체 ORDER BY(긴급 공지 상단 고정 + 최신순)와 충돌하지 않도록 정렬 없는 PageRequest 전달
        Pageable unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return boardRepository.searchNotices(categoryId, normalizedNoticeType, normalizedSearchType, trimmed, unsorted);
    }

    @Transactional(readOnly = true)
    public Page<Board> searchAllBoards(String searchType, String keyword, Pageable pageable) {
        String trimmed = (keyword == null) ? "" : keyword.trim();
        if (trimmed.isEmpty()) {
            return Page.empty(pageable);
        }
        if ("titleContent".equals(searchType)) {
            return boardRepository.searchAllByTitleOrContent(trimmed, pageable);
        }
        if ("nickname".equals(searchType)) {
            return boardRepository.searchAllByNickname(trimmed, pageable);
        }
        return boardRepository.findByTitleContaining(trimmed, pageable);
    }

    @Transactional(readOnly = true)
    public List<Board> getRandomPopularBoards(long minLikes, int limit) {
        List<Integer> candidateIds = new ArrayList<>(boardRepository.findBoardIdsWithMinLikes(minLikes));
        if (!candidateIds.isEmpty()) {
            Collections.shuffle(candidateIds);
            List<Integer> pickedIds = candidateIds.subList(0, Math.min(limit, candidateIds.size()));
            Map<Integer, Board> byId = boardRepository.findAllById(pickedIds).stream()
                    .collect(Collectors.toMap(Board::getId, Function.identity(), (a, b) -> a));
            List<Board> ordered = new ArrayList<>(pickedIds.size());
            for (Integer id : pickedIds) {
                Board board = byId.get(id);
                if (board != null) {
                    ordered.add(board);
                }
            }
            return ordered;
        }
        // 추천 10+ 글이 없으면 최근 7일 추천 1개 이상 인기글로 폴백 (그래도 없으면 빈 목록 -> 메인 섹션 숨김)
        Timestamp sevenDaysAgo = Timestamp.from(Instant.now().minus(7, ChronoUnit.DAYS));
        return boardRepository.findRecentPopularBoards(sevenDaysAgo, PageRequest.of(0, limit));
    }

    @Transactional(readOnly = true)
    public Page<Board> getPopularBoardsByCategory(int categoryId, Pageable pageable) {
        // JPQL 자체 ORDER BY와 충돌하지 않도록 정렬 없는 PageRequest로 페이지 번호·크기만 전달
        Pageable unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return boardRepository.findPopularByCategoryId(categoryId, unsorted);
    }

    @Transactional
    public BoardLikeResponseDto toggleLike(int boardId, User user) {
        Board board = boardRepository.findById(boardId)
                .orElseThrow(() -> new IllegalArgumentException("게시글을 찾을 수 없습니다."));
        if (board.getCategory() != null && board.getCategory().isAdminOnly()) {
            throw new AccessDeniedException("공지사항에는 추천할 수 없습니다.");
        }

        Optional<BoardLike> existing = boardLikeRepository.findByBoardIdAndUserId(boardId, user.getId());
        boolean liked;
        if (existing.isPresent()) {
            boardLikeRepository.delete(existing.get());
            boardLikeRepository.flush();
            liked = false;
        } else {
            BoardLike boardLike = BoardLike.builder()
                    .board(board)
                    .user(user)
                    .build();
            boardLikeRepository.save(boardLike);
            liked = true;
        }

        long likeCount = boardLikeRepository.countByBoardId(boardId);

        // 게시글이 추천 10개를 처음 돌파했을 때 작성자에게 1회만 알림 생성 (9↔10 재토글·11+ 중복 스팸 방지)
        if (liked && likeCount >= POPULAR_NOTIFY_THRESHOLD && board.getUser() != null
                && !notificationRepository.existsByBoardIdAndType(boardId, NOTIFY_TYPE_POPULAR_10)) {
            String message = "'" + abbreviateTitle(board.getTitle()) + "' 글이 추천 10개를 돌파했습니다!";
            notificationRepository.save(Notification.builder()
                    .receiver(board.getUser())
                    .board(board)
                    .type(NOTIFY_TYPE_POPULAR_10)
                    .message(message)
                    .checked(false)
                    .build());
        }

        return new BoardLikeResponseDto(liked, likeCount);
    }

    private String abbreviateTitle(String title) {
        if (title == null) {
            return "";
        }
        String trimmed = title.trim();
        return trimmed.length() > 30 ? trimmed.substring(0, 30) + "…" : trimmed;
    }

    @Transactional(readOnly = true)
    public List<NotificationDto> getUnreadNotifications(int loginUserId) {
        return notificationRepository.findTop20ByReceiverIdAndCheckedFalseOrderByIdDesc(loginUserId)
                .stream()
                .map(NotificationDto::from)
                .toList();
    }

    @Transactional
    public void markNotificationRead(int notificationId, int loginUserId) {
        notificationRepository.findByIdAndReceiverId(notificationId, loginUserId)
                .ifPresent(n -> n.setChecked(true));
    }

    @Transactional
    public void markAllNotificationsRead(int loginUserId) {
        notificationRepository.markAllCheckedByReceiverId(loginUserId);
    }

    @Transactional
    public void markBoardNotificationsRead(int boardId, int loginUserId) {
        notificationRepository.markCheckedByReceiverIdAndBoardId(loginUserId, boardId);
    }

    @Transactional(readOnly = true)
    public long getLikeCount(int boardId) {
        return boardLikeRepository.countByBoardId(boardId);
    }

    @Transactional(readOnly = true)
    public boolean hasUserLiked(int boardId, Integer userId) {
        return userId != null && boardLikeRepository.existsByBoardIdAndUserId(boardId, userId);
    }

    @Transactional(readOnly = true)
    public Map<Integer, Long> getLikeCountsByBoards(List<Board> boards) {
        if (boards == null || boards.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Integer> boardIds = boards.stream().map(Board::getId).toList();
        Map<Integer, Long> result = new HashMap<>();
        for (Object[] row : boardLikeRepository.countGroupByBoardIds(boardIds)) {
            result.put(((Number) row[0]).intValue(), ((Number) row[1]).longValue());
        }
        return result;
    }

    @Transactional(readOnly = true) // 조회 전용 트랜잭션 (변경 감지용 스냅샷 생략 등 최적화)
    public Map<Integer, Long> getReplyCountsByBoards(Collection<Board> boards) {
        // 게시글이 없으면 쿼리 없이 빈 Map 반환
        if (boards == null || boards.isEmpty()) {
            return Collections.emptyMap();
        }

        // Board 목록에서 ID만 뽑고 중복 제거
        List<Integer> boardIds = boards.stream().map(Board::getId).distinct().toList();
        Map<Integer, Long> result = new HashMap<>();
        // 한 번의 쿼리로 게시글별 댓글 수를 가져와 Map에 담기
        for (Object[] row : replyRepository.countGroupByBoardIds(boardIds)) {
            result.put(((Number) row[0]).intValue(), ((Number) row[1]).longValue());
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Board getBoardDetail(int id) {
        Board board = boardRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("삭제되었거나 존재하지 않는 게시글입니다."));
        if (board.getReplys() != null) {
            board.getReplys().size();
        }
        return board;
    }

    @Transactional
    public void deleteBoard(int id, int loginUserId) {
        Board board = boardRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("글 삭제 실패: 게시글을 찾을 수 없습니다."));

        // 탈퇴 유저(user == null)의 게시글은 누구도 삭제할 수 없도록 NPE 방어 포함
        if (board.getUser() == null || board.getUser().getId() != loginUserId) {
            throw new AccessDeniedException("본인이 작성한 게시글만 삭제할 수 있습니다.");
        }
        notificationRepository.deleteByBoardId(id);
        boardLikeRepository.deleteByBoardId(id);
        boardRepository.delete(board);
    }

    @Transactional
    public void updateBoard(int id, BoardSaveRequestDto request, int loginUserId) {
        Board board = boardRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("글 찾기 실패: 아이디 찾이 못함"));

        // 탈퇴 유저(user == null)의 게시글은 누구도 수정할 수 없도록 NPE 방어 포함
        if (board.getUser() == null || board.getUser().getId() != loginUserId) {
            throw new AccessDeniedException("본인이 작성한 게시글만 수정할 수 있습니다.");
        }
        String title = (request == null || request.getTitle() == null) ? "" : request.getTitle().trim();
        if (title.isEmpty()) {
            throw new IllegalArgumentException("제목을 입력해주세요.");
        }

        Category effectiveCategory = board.getCategory();
        if (request.getCategoryId() != null && request.getCategoryId() > 0) {
            Category category = categoryRepository.findById(request.getCategoryId())
                    .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 카테고리입니다."));
            if (category.isAdminOnly() && board.getUser().getRole() != RoleType.ADMIN) {
                throw new AccessDeniedException("관리자만 작성할 수 있는 게시판입니다.");
            }
            board.setCategory(category);
            effectiveCategory = category;
        }

        if (effectiveCategory != null && effectiveCategory.isAdminOnly()) {
            if (request.getNoticeType() != null) {
                board.setNoticeType(normalizeNoticeType(effectiveCategory, request.getNoticeType()));
            } else if (board.getNoticeType() == null || board.getNoticeType().isBlank()) {
                board.setNoticeType(NOTICE_TYPE_NORMAL);
            }
        } else {
            board.setNoticeType(null);
        }

        board.setTitle(title);
        board.setContent(HtmlSanitizer.sanitize(request.getContent()));
    }

    @Transactional
    public void createReply(ReplySaveRequestDto replySaveRequestDto) {
        createReply(replySaveRequestDto, "회원");
    }

    @Transactional
    public void createReply(ReplySaveRequestDto replySaveRequestDto, String commenterName) {
        Board board = boardRepository.findById(replySaveRequestDto.getBoardId())
                .orElseThrow(() -> new IllegalArgumentException("댓글 작성 실패: 게시글을 찾을 수 없습니다."));
        if (board.getCategory() != null && board.getCategory().isAdminOnly()) {
            throw new AccessDeniedException("공지사항에는 댓글을 작성할 수 없습니다.");
        }

        int result = replyRepository.mSave(
                replySaveRequestDto.getUserId(),
                replySaveRequestDto.getBoardId(),
                replySaveRequestDto.getContent(),
                Timestamp.from(Instant.now()));
        log.debug("Reply created: boardId={}, affectedRows={}", replySaveRequestDto.getBoardId(), result);

        // 타인이 내 게시글에 댓글을 단 경우에만 작성자에게 알림 생성 (본인 댓글·탈퇴 작성자 제외)
        if (board.getUser() != null && board.getUser().getId() != replySaveRequestDto.getUserId()) {
            String actor = (commenterName == null || commenterName.isBlank()) ? "회원" : commenterName;
            String message = actor + "님이 '" + abbreviateTitle(board.getTitle()) + "' 글에 댓글을 남겼습니다.";
            notificationRepository.save(Notification.builder()
                    .receiver(board.getUser())
                    .board(board)
                    .type(NOTIFY_TYPE_REPLY)
                    .message(message)
                    .checked(false)
                    .build());
        }
    }

    @Transactional
    public void deleteReply(int replyId, int loginUserId) {
        Reply reply = replyRepository.findById(replyId)
                .orElseThrow(() -> new IllegalArgumentException("댓글 삭제 실패: 댓글을 찾을 수 없습니다."));

        // 탈퇴 유저(user == null)의 댓글은 누구도 삭제할 수 없도록 NPE 방어 포함
        if (reply.getUser() == null || reply.getUser().getId() != loginUserId) {
            throw new AccessDeniedException("본인이 작성한 댓글만 삭제할 수 있습니다.");
        }
        replyRepository.delete(reply);
    }

    @Transactional
    public void increaseViewCount(int id) {
        boardRepository.increaseCount(id);
    }
}
