package com.example.my_blog.service;


import com.example.my_blog.dto.BoardLikeResponseDto;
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
import com.example.my_blog.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// 스프링이 컴포넌트 스캔을 통해서 Bean에 등록, IoC를 해줌

@Service
@RequiredArgsConstructor // 생성자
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
    public void 글쓰기(Board board, User user) { // title, content
        if (board.getCategory() == null || board.getCategory().getId() <= 0) {
            throw new IllegalArgumentException("카테고리를 선택해주세요.");
        }
        Category category = categoryRepository.findById(board.getCategory().getId())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 카테고리입니다."));
        if (category.isAdminOnly() && user.getRole() != RoleType.ADMIN) {
            throw new AccessDeniedException("관리자만 작성할 수 있는 게시판입니다.");
        }

        board.setCategory(category);
        board.setNoticeType(normalizeNoticeType(category, board.getNoticeType()));
        board.setCount(0);  // 조회수는 0으로 초기설정
        board.setUser(user);
        boardRepository.save(board);
    }

    private String normalizeNoticeType(Category category, String rawNoticeType) {
        if (category == null || !category.isAdminOnly()) {
            return null;
        }
        return NOTICE_TYPE_URGENT.equals(rawNoticeType) ? NOTICE_TYPE_URGENT : NOTICE_TYPE_NORMAL;
    }

    @Transactional(readOnly = true)
    public List<Category> 전체카테고리목록() {
        return categoryRepository.findAllByOrderByAdminOnlyDescIdAsc();
    }

    @Transactional(readOnly = true)
    public Category 카테고리조회(int categoryId) {
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 게시판입니다."));
    }

    @Transactional(readOnly = true)
    public Map<Integer, List<Board>> 카테고리별최신글목록(List<Category> categories) {
        Map<Integer, List<Board>> result = new LinkedHashMap<>();
        for (Category category : categories) {
            result.put(category.getId(), boardRepository.findTop5ByCategoryIdOrderByIdDesc(category.getId()));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Integer 최신공지글ID(Integer noticeCategoryId) {
        if (noticeCategoryId == null) {
            return null;
        }
        return boardRepository.findTop1ByCategoryIdOrderByIdDesc(noticeCategoryId)
                .map(Board::getId)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public List<Category> 작성가능카테고리목록(User user) {
        List<Category> all = categoryRepository.findAllByOrderByAdminOnlyDescIdAsc();
        if (user != null && user.getRole() == RoleType.ADMIN) {
            return all;
        }
        return all.stream().filter(c -> !c.isAdminOnly()).toList();
    }

    @Transactional(readOnly = true) // select만 하므로
    public Page<Board> 글목록(Pageable pageable) {
        return boardRepository.findAll(pageable); // 반환타입을 Page<Board>
    }

    @Transactional(readOnly = true)
    public Page<Board> 글목록(int categoryId, Pageable pageable) {
        return boardRepository.findByCategoryId(categoryId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Board> 글목록검색(int categoryId, String searchType, String keyword, Pageable pageable) {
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
    public Page<Board> 공지목록검색(int categoryId, String noticeType, String searchType, String keyword, Pageable pageable) {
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
    public Page<Board> 통합검색(String searchType, String keyword, Pageable pageable) {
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
    public List<Board> 구름랜덤인기글(long minLikes, int limit) {
        List<Board> candidates = new ArrayList<>(boardRepository.findBoardsWithMinLikes(minLikes));
        if (candidates.isEmpty()) {
            return Collections.emptyList();
        }
        Collections.shuffle(candidates);
        return candidates.subList(0, Math.min(limit, candidates.size()));
    }

    @Transactional(readOnly = true)
    public Page<Board> 카테고리인기글목록(int categoryId, Pageable pageable) {
        // JPQL 자체 ORDER BY와 충돌하지 않도록 정렬 없는 PageRequest로 페이지 번호·크기만 전달
        Pageable unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return boardRepository.findPopularByCategoryId(categoryId, unsorted);
    }

    @Transactional
    public BoardLikeResponseDto 좋아요토글(int boardId, User user) {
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
    public List<NotificationDto> 미읽음알림목록(int loginUserId) {
        return notificationRepository.findTop20ByReceiverIdAndCheckedFalseOrderByIdDesc(loginUserId)
                .stream()
                .map(NotificationDto::from)
                .toList();
    }

    @Transactional
    public void 알림읽음처리(int notificationId, int loginUserId) {
        notificationRepository.findByIdAndReceiverId(notificationId, loginUserId)
                .ifPresent(n -> n.setChecked(true));
    }

    @Transactional
    public void 전체알림읽음처리(int loginUserId) {
        notificationRepository.markAllCheckedByReceiverId(loginUserId);
    }

    @Transactional
    public void 게시글알림읽음처리(int boardId, int loginUserId) {
        notificationRepository.markCheckedByReceiverIdAndBoardId(loginUserId, boardId);
    }

    @Transactional(readOnly = true)
    public long 좋아요수조회(int boardId) {
        return boardLikeRepository.countByBoardId(boardId);
    }

    @Transactional(readOnly = true)
    public boolean 좋아요여부조회(int boardId, Integer userId) {
        return userId != null && boardLikeRepository.existsByBoardIdAndUserId(boardId, userId);
    }

    @Transactional(readOnly = true)
    public Map<Integer, Long> 게시글별좋아요수목록(List<Board> boards) {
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


    // Optional 반환함
    @Transactional(readOnly = true) // select만 하므로
    public Board 글상세보기(int id) {
        return boardRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("삭제되었거나 존재하지 않는 게시글입니다."));
    }

    @Transactional
    public void 글삭제하기(int id, int loginUserId) {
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
    public void 글수정하기(int id, Board requestBoard, int loginUserId) {

        Board board = boardRepository.findById(id)
                .orElseThrow(() -> {
                    return new IllegalArgumentException("글 찾기 실패: 아이디 찾이 못함");
                }); // 영속화 완료

        // 탈퇴 유저(user == null)의 게시글은 누구도 수정할 수 없도록 NPE 방어 포함
        if (board.getUser() == null || board.getUser().getId() != loginUserId) {
            throw new AccessDeniedException("본인이 작성한 게시글만 수정할 수 있습니다.");
        }

        Category effectiveCategory = board.getCategory();
        if (requestBoard.getCategory() != null && requestBoard.getCategory().getId() > 0) {
            Category category = categoryRepository.findById(requestBoard.getCategory().getId())
                    .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 카테고리입니다."));
            if (category.isAdminOnly() && board.getUser().getRole() != RoleType.ADMIN) {
                throw new AccessDeniedException("관리자만 작성할 수 있는 게시판입니다.");
            }
            board.setCategory(category);
            effectiveCategory = category;
        }

        if (effectiveCategory != null && effectiveCategory.isAdminOnly()) {
            if (requestBoard.getNoticeType() != null) {
                board.setNoticeType(normalizeNoticeType(effectiveCategory, requestBoard.getNoticeType()));
            } else if (board.getNoticeType() == null || board.getNoticeType().isBlank()) {
                board.setNoticeType(NOTICE_TYPE_NORMAL);
            }
        } else {
            board.setNoticeType(null);
        }

        board.setTitle(requestBoard.getTitle());
        board.setContent(requestBoard.getContent());
        // 1. 해당 함수 종료시(Service가 종료될 때) 트랜잭션이 종료됩니다.
        // 2. 이때 더티체킹이 일어남(영속화되어 있던 board 데이터가 달라졌기 때문에)
        // 3. 자동으로 업데이트가 됨 , DB flush

    }

    // boardApiControlle ->replySave()에서 어떤 데이터를 service에서 요청하는지 확인
    // reply, boardId, principal(User오브젝트를 담고있음)
    @Transactional
    public void 댓글쓰기(ReplySaveRequestDto replySaveRequestDto) {
        댓글쓰기(replySaveRequestDto, "회원");
    }

    @Transactional
    public void 댓글쓰기(ReplySaveRequestDto replySaveRequestDto, String commenterName) {
        Board board = boardRepository.findById(replySaveRequestDto.getBoardId())
                .orElseThrow(() -> new IllegalArgumentException("댓글 작성 실패: 게시글을 찾을 수 없습니다."));
        if (board.getCategory() != null && board.getCategory().isAdminOnly()) {
            throw new AccessDeniedException("공지사항에는 댓글을 작성할 수 없습니다.");
        }

        int result = replyRepository.mSave(replySaveRequestDto.getUserId(), replySaveRequestDto.getBoardId(), replySaveRequestDto.getContent());
        System.out.println("boardService : " + result);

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
    public void 댓글삭제(int replyId, int loginUserId) {
        Reply reply = replyRepository.findById(replyId)
                .orElseThrow(() -> new IllegalArgumentException("댓글 삭제 실패: 댓글을 찾을 수 없습니다."));

        // 탈퇴 유저(user == null)의 댓글은 누구도 삭제할 수 없도록 NPE 방어 포함
        if (reply.getUser() == null || reply.getUser().getId() != loginUserId) {
            throw new AccessDeniedException("본인이 작성한 댓글만 삭제할 수 있습니다.");
        }
        replyRepository.delete(reply);
    }
    
    @Transactional
    public void 조회수증가(int id) {
        boardRepository.increaseCount(id);
    }

/* 전통적인 로그인방식
    @Transactional(readOnly = true) // Select 할때 트랜잭션 시작, 서비스 종료시에 트랜잭션 종료 (정합성 유지시킬 수 있음)
    public User 로그인(User user) {
        //  userRepository에 해당 기능이 없어서 따로 만들어줘야 함.
        return userRepository.findByUsernameAndPassword(user.getUsername(), user.getPassword());


    }
*/

}
