package com.example.my_blog.service;

import com.example.my_blog.model.Board;
import com.example.my_blog.model.Category;
import com.example.my_blog.model.Reply;
import com.example.my_blog.model.RoleType;
import com.example.my_blog.model.User;
import com.example.my_blog.repository.BoardLikeRepository;
import com.example.my_blog.repository.BoardRepository;
import com.example.my_blog.repository.CategoryRepository;
import com.example.my_blog.repository.MessageRepository;
import com.example.my_blog.repository.NotificationRepository;
import com.example.my_blog.repository.ReplyRepository;
import com.example.my_blog.repository.ReportRepository;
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
    private CategoryRepository categoryRepository;

    @Mock
    private BoardLikeRepository boardLikeRepository;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private UserService userService;

    @InjectMocks
    private AdminService adminService;

    @Test
    void 관리자가_본인_계정을_강제탈퇴하려하면_예외가_발생한다() {
        assertThatThrownBy(() -> adminService.forceWithdrawUser(1, 1))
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

        adminService.forceWithdrawUser(7, 1);

        verify(userService, times(1)).unlinkKakaoUser(987654321L);
        verify(notificationRepository, times(1)).deleteByReceiverId(7);
        verify(boardLikeRepository, times(1)).deleteByUserId(7);
        verify(reportRepository, times(1)).detachReporter(7);
        verify(reportRepository, times(1)).detachReportedUser(7);
        verify(reportRepository, times(1)).detachProcessedBy(7);
        verify(messageRepository, times(1)).detachSender(7);
        verify(messageRepository, times(1)).detachReceiver(7);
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

        adminService.deleteBoard(10);
        adminService.deleteReply(20);

        verify(notificationRepository, times(1)).deleteByBoardId(10);
        verify(boardLikeRepository, times(1)).deleteByBoardId(10);
        verify(boardRepository, times(1)).delete(board);
        verify(replyRepository, times(1)).delete(reply);
    }

    @Test
    void 관리자는_카테고리를_생성할_수_있고_공지사항은_삭제할_수_없다() {
        when(categoryRepository.existsByName("질문게시판")).thenReturn(false);
        adminService.createCategory("질문게시판", false);
        verify(categoryRepository, times(1)).save(any(Category.class));

        Category notice = Category.builder().id(1).name("공지사항").adminOnly(true).build();
        when(categoryRepository.findById(1)).thenReturn(Optional.of(notice));
        assertThatThrownBy(() -> adminService.deleteCategory(1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("기본 공지사항 카테고리는 삭제할 수 없습니다.");
        verify(categoryRepository, never()).delete(any());

        Category custom = Category.builder().id(3).name("잡담").adminOnly(false).build();
        when(categoryRepository.findById(3)).thenReturn(Optional.of(custom));
        adminService.deleteCategory(3);
        verify(boardRepository, times(1)).detachCategory(3);
        verify(categoryRepository, times(1)).delete(custom);
    }
}
