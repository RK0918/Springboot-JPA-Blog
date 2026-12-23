package com.example.my_blog.service;

import com.example.my_blog.model.Board;
import com.example.my_blog.model.Reply;
import com.example.my_blog.model.User;
import com.example.my_blog.repository.BoardRepository;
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
    private final UserService userService;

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

        replyRepository.detachUser(targetUserId);
        boardRepository.detachUser(targetUserId);
        userRepository.deleteById(targetUserId);
    }
}
