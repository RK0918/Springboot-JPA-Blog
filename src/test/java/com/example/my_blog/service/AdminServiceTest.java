package com.example.my_blog.service;

import com.example.my_blog.model.Board;
import com.example.my_blog.model.Reply;
import com.example.my_blog.model.RoleType;
import com.example.my_blog.model.User;
import com.example.my_blog.repository.BoardRepository;
import com.example.my_blog.repository.ReplyRepository;
import com.example.my_blog.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private BoardRepository boardRepository;

    @Mock
    private ReplyRepository replyRepository;

    @Mock
    private UserService userService;

    @InjectMocks
    private AdminService adminService;

    @Test
    void 관리자가_본인_계정을_강제탈퇴하려하면_예외가_발생한다() {
        assertThatThrownBy(() -> adminService.관리자_유저강제탈퇴(1, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("본인 관리자 계정은 강제 탈퇴할 수 없습니다.");
        verify(userRepository, never()).deleteById(anyInt());
    }

    @Test
    void 관리자가_카카오_유저를_강제탈퇴시키면_Unlink후_익명화하고_삭제한다() {
        User target = User.builder()
                .id(7)
                .username("kakao_987654321")
                .oauth("kakao")
                .role(RoleType.USER)
                .build();
        when(userRepository.findById(7)).thenReturn(Optional.of(target));

        adminService.관리자_유저강제탈퇴(7, 1);

        verify(userService, times(1)).unlinkKakaoUser(987654321L);
        verify(replyRepository, times(1)).detachUser(7);
        verify(boardRepository, times(1)).detachUser(7);
        verify(userRepository, times(1)).deleteById(7);
    }

    @Test
    void 관리자는_타인의_게시글과_댓글을_삭제할_수_있다() {
        Board board = Board.builder().id(10).title("문제 글").build();
        Reply reply = Reply.builder().id(20).content("문제 댓글").build();
        when(boardRepository.findById(10)).thenReturn(Optional.of(board));
        when(replyRepository.findById(20)).thenReturn(Optional.of(reply));

        adminService.관리자_게시글삭제(10);
        adminService.관리자_댓글삭제(20);

        verify(boardRepository, times(1)).delete(board);
        verify(replyRepository, times(1)).delete(reply);
    }
}
