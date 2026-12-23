package com.example.my_blog.service;

import com.example.my_blog.model.Board;
import com.example.my_blog.model.Category;
import com.example.my_blog.model.Reply;
import com.example.my_blog.model.User;
import com.example.my_blog.repository.BoardLikeRepository;
import com.example.my_blog.repository.BoardRepository;
import com.example.my_blog.repository.CategoryRepository;
import com.example.my_blog.repository.NotificationRepository;
import com.example.my_blog.repository.ReplyRepository;
import com.example.my_blog.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserRepository userRepository;
    private final BoardRepository boardRepository;
    private final ReplyRepository replyRepository;
    private final CategoryRepository categoryRepository;
    private final BoardLikeRepository boardLikeRepository;
    private final NotificationRepository notificationRepository;
    private final UserService userService;

    @Transactional(readOnly = true)
    public List<Category> 전체카테고리목록() {
        return categoryRepository.findAllByOrderByAdminOnlyDescIdAsc();
    }

    @Transactional
    public Category 관리자_카테고리생성(String name, boolean adminOnly) {
        String trimmed = (name == null) ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("카테고리 이름을 입력해주세요.");
        }
        if (categoryRepository.existsByName(trimmed)) {
            throw new IllegalArgumentException("이미 존재하는 카테고리입니다.");
        }
        Category category = Category.builder()
                .name(trimmed)
                .adminOnly(adminOnly)
                .build();
        return categoryRepository.save(category);
    }

    @Transactional
    public void 관리자_카테고리삭제(int categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("삭제할 카테고리를 찾을 수 없습니다."));
        if ("공지사항".equals(category.getName())) {
            throw new IllegalArgumentException("기본 공지사항 카테고리는 삭제할 수 없습니다.");
        }
        boardRepository.detachCategory(categoryId);
        categoryRepository.delete(category);
    }

    @Transactional(readOnly = true)
    public List<User> 전체유저목록() {
        return userRepository.findAll(Sort.by(Sort.Direction.DESC, "id"));
    }

    @Transactional(readOnly = true)
    public List<Board> 전체게시글목록() {
        return boardRepository.findAll(Sort.by(Sort.Direction.DESC, "id"));
    }

    @Transactional(readOnly = true)
    public List<Reply> 전체댓글목록() {
        return replyRepository.findAll(Sort.by(Sort.Direction.DESC, "id"));
    }

    @Transactional
    public void 관리자_게시글삭제(int boardId) {
        Board board = boardRepository.findById(boardId)
                .orElseThrow(() -> new IllegalArgumentException("삭제할 게시글을 찾을 수 없습니다."));
        notificationRepository.deleteByBoardId(boardId);
        boardLikeRepository.deleteByBoardId(boardId);
        boardRepository.delete(board);
    }

    @Transactional
    public void 관리자_댓글삭제(int replyId) {
        Reply reply = replyRepository.findById(replyId)
                .orElseThrow(() -> new IllegalArgumentException("삭제할 댓글을 찾을 수 없습니다."));
        replyRepository.delete(reply);
    }

    @Transactional
    public void 관리자_유저강제탈퇴(int targetUserId, int adminUserId) {
        if (targetUserId == adminUserId) {
            throw new IllegalArgumentException("본인 관리자 계정은 강제 탈퇴할 수 없습니다.");
        }

        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("탈퇴시킬 유저를 찾을 수 없습니다."));

        // 카카오 유저는 앱 연결 끊기(Unlink) 시도 (이미 외부 해제된 경우라도 DB 정리를 막지 않음)
        if ("kakao".equals(target.getOauth()) && target.getUsername() != null) {
            int idx = target.getUsername().lastIndexOf("_");
            if (idx != -1 && idx + 1 < target.getUsername().length()) {
                try {
                    Long kakaoId = Long.parseLong(target.getUsername().substring(idx + 1));
                    userService.unlinkKakaoUser(kakaoId);
                } catch (Exception ignored) {
                    // 외부 카카오 Unlink 실패 시에도 운영 DB 탈퇴·익명화는 계속 수행
                }
            }
        }

        notificationRepository.deleteByReceiverId(targetUserId);
        boardLikeRepository.deleteByUserId(targetUserId);
        replyRepository.detachUser(targetUserId);
        boardRepository.detachUser(targetUserId);
        userRepository.deleteById(targetUserId);
    }
}
