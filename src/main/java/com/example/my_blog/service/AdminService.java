package com.example.my_blog.service;

import com.example.my_blog.model.Board;
import com.example.my_blog.model.Category;
import com.example.my_blog.model.Reply;
import com.example.my_blog.model.User;
import com.example.my_blog.repository.BoardLikeRepository;
import com.example.my_blog.repository.BoardRepository;
import com.example.my_blog.repository.CategoryRepository;
import com.example.my_blog.repository.MessageRepository;
import com.example.my_blog.repository.NotificationRepository;
import com.example.my_blog.repository.ReplyRepository;
import com.example.my_blog.repository.ReportRepository;
import com.example.my_blog.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserRepository userRepository;
    private final BoardRepository boardRepository;
    private final ReplyRepository replyRepository;
    private final CategoryRepository categoryRepository;
    private final BoardLikeRepository boardLikeRepository;
    private final MessageRepository messageRepository;
    private final NotificationRepository notificationRepository;
    private final ReportRepository reportRepository;
    private final UserService userService;

    @Transactional(readOnly = true)
    public List<Category> getAllCategories() {
        return categoryRepository.findAllByOrderByAdminOnlyDescIdAsc();
    }

    @Transactional
    public Category createCategory(String name, boolean adminOnly) {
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
    public void deleteCategory(int categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("삭제할 카테고리를 찾을 수 없습니다."));
        if ("공지사항".equals(category.getName())) {
            throw new IllegalArgumentException("기본 공지사항 카테고리는 삭제할 수 없습니다.");
        }
        boardRepository.detachCategory(categoryId);
        categoryRepository.delete(category);
    }

    @Transactional(readOnly = true)
    public List<User> getAllUsers() {
        return userRepository.findAll(Sort.by(Sort.Direction.DESC, "id"));
    }

    @Transactional(readOnly = true)
    public List<Board> getAllBoards() {
        return boardRepository.findAll(Sort.by(Sort.Direction.DESC, "id"));
    }

    @Transactional(readOnly = true)
    public List<Reply> getAllReplies() {
        return replyRepository.findAll(Sort.by(Sort.Direction.DESC, "id"));
    }

    @Transactional
    public void deleteBoard(int boardId) {
        Board board = boardRepository.findById(boardId)
                .orElseThrow(() -> new IllegalArgumentException("삭제할 게시글을 찾을 수 없습니다."));
        notificationRepository.deleteByBoardId(boardId);
        boardLikeRepository.deleteByBoardId(boardId);
        boardRepository.delete(board);
    }

    @Transactional
    public void deleteReply(int replyId) {
        Reply reply = replyRepository.findById(replyId)
                .orElseThrow(() -> new IllegalArgumentException("삭제할 댓글을 찾을 수 없습니다."));
        replyRepository.delete(reply);
    }

    @Transactional
    public void forceWithdrawUser(int targetUserId, int adminUserId) {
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
                } catch (Exception e) {
                    log.warn("Kakao unlink skipped during admin force withdraw: targetUserId={}, reason={}",
                            targetUserId, e.getMessage());
                }
            }
        }

        notificationRepository.deleteByReceiverId(targetUserId);
        boardLikeRepository.deleteByUserId(targetUserId);
        reportRepository.detachReporter(targetUserId);
        reportRepository.detachReportedUser(targetUserId);
        reportRepository.detachProcessedBy(targetUserId);
        messageRepository.detachSender(targetUserId);
        messageRepository.detachReceiver(targetUserId);
        replyRepository.detachUser(targetUserId);
        boardRepository.detachUser(targetUserId);
        userRepository.deleteById(targetUserId);
    }
}
