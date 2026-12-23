package com.example.my_blog.service;


import com.example.my_blog.dto.BoardLikeResponseDto;
import com.example.my_blog.dto.ReplySaveRequestDto;
import com.example.my_blog.model.Board;
import com.example.my_blog.model.BoardLike;
import com.example.my_blog.model.Category;
import com.example.my_blog.model.Reply;
import com.example.my_blog.model.RoleType;
import com.example.my_blog.model.User;
import com.example.my_blog.repository.BoardLikeRepository;
import com.example.my_blog.repository.BoardRepository;
import com.example.my_blog.repository.CategoryRepository;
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

    private final BoardRepository boardRepository;
    private final ReplyRepository replyRepository;
    private final CategoryRepository categoryRepository;
    private final BoardLikeRepository boardLikeRepository;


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
        board.setCount(0);  // 조회수는 0으로 초기설정
        board.setUser(user);
        boardRepository.save(board);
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
        return new BoardLikeResponseDto(liked, likeCount);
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
                .orElseThrow(() -> {
                    return new IllegalArgumentException("글 상세보기 실패: 아이디 찾이 못함");
                });
    }

    @Transactional
    public void 글삭제하기(int id, int loginUserId) {
        Board board = boardRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("글 삭제 실패: 게시글을 찾을 수 없습니다."));

        // 탈퇴 유저(user == null)의 게시글은 누구도 삭제할 수 없도록 NPE 방어 포함
        if (board.getUser() == null || board.getUser().getId() != loginUserId) {
            throw new AccessDeniedException("본인이 작성한 게시글만 삭제할 수 있습니다.");
        }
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

        if (requestBoard.getCategory() != null && requestBoard.getCategory().getId() > 0) {
            Category category = categoryRepository.findById(requestBoard.getCategory().getId())
                    .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 카테고리입니다."));
            if (category.isAdminOnly() && board.getUser().getRole() != RoleType.ADMIN) {
                throw new AccessDeniedException("관리자만 작성할 수 있는 게시판입니다.");
            }
            board.setCategory(category);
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


/* ReplyRepository에서 네이티브쿼리 작성시, 영속화할 필요가 없어짐

        User user = userRepository.findById(replySaveRequestDto.getUserId())
                .orElseThrow(() -> {
                    return new IllegalArgumentException("댓글 쓰기 실패 : 유저 id 찾기 실패");
                }); // 영속화 완료

        Board board = boardRepository.findById(replySaveRequestDto.getBoardId())
                .orElseThrow(() -> {
                    return new IllegalArgumentException("댓글 쓰기 실패 : 게시글 id 찾기 실패");
                }); // 영속화 완료


        // dto로 인해 userRepository를 di해서 @AutoWired 해줌
        // reply 객체를 따로 만들어줄건데 builder

        Reply reply = Reply.builder()
                .user(user)
                .board(board)
                .content(replySaveRequestDto.getContent())
                .build();

        // 아래 코드로도 가능한데 builder 패턴으로도 가능
        // Reply reply = new Reply();
        // reply.update(user, board, replySaveRequestDto.getContent());


        replyRepository.save(reply);
*/

        // ReplyRepository에서 네이티브쿼리 작성시, 영속화할 필요가 없어짐
        // dto 설정 -> repository에서 네이티브쿼리 작성
        int result = replyRepository.mSave(replySaveRequestDto.getUserId(), replySaveRequestDto.getBoardId(), replySaveRequestDto.getContent());
        System.out.println("boardService : " + result);
        // 오브젝트를 출력하게되면 자동으로 toString()이 호출됨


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
