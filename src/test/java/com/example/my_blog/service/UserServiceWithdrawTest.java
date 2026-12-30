package com.example.my_blog.service;

import com.example.my_blog.model.User;
import com.example.my_blog.repository.BoardLikeRepository;
import com.example.my_blog.repository.BoardRepository;
import com.example.my_blog.repository.MessageRepository;
import com.example.my_blog.repository.NotificationRepository;
import com.example.my_blog.repository.ReplyRepository;
import com.example.my_blog.repository.ReportRepository;
import com.example.my_blog.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceWithdrawTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private BoardRepository boardRepository;

    @Mock
    private BoardLikeRepository boardLikeRepository;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private ReplyRepository replyRepository;

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private BCryptPasswordEncoder encoder;

    // 외부 카카오 API(unlinkKakaoUser)만 격리 모킹하고 실제 withdraw() 로직을 검증하기 위해 spy 사용
    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = spy(new UserService(
                boardRepository, boardLikeRepository, messageRepository, notificationRepository,
                replyRepository, reportRepository, userRepository, encoder
        ));
    }

    @Test
    void 일반회원_비밀번호_불일치시_예외가_발생하고_익명화나_삭제가_실행되지_않는다() {
        User user = User.builder().id(1).username("user1").password("hashed").oauth(null).build();
        when(userRepository.findById(1)).thenReturn(Optional.of(user));
        when(encoder.matches("wrongPw", "hashed")).thenReturn(false);

        assertThatThrownBy(() -> userService.withdraw(1, "wrongPw"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("비밀번호가 일치하지 않습니다.");

        verify(notificationRepository, never()).deleteByReceiverId(anyInt());
        verify(boardLikeRepository, never()).deleteByUserId(anyInt());
        verify(replyRepository, never()).detachUser(anyInt());
        verify(boardRepository, never()).detachUser(anyInt());
        verify(userRepository, never()).deleteById(anyInt());
    }

    @Test
    void 일반회원_탈퇴시_게시글과_댓글은_삭제하지_않고_작성자만_익명화한_뒤_계정을_삭제한다() {
        User user = User.builder().id(1).username("user1").password("hashed").oauth(null).build();
        when(userRepository.findById(1)).thenReturn(Optional.of(user));
        when(encoder.matches("correctPw", "hashed")).thenReturn(true);

        userService.withdraw(1, "correctPw");

        InOrder inOrder = inOrder(notificationRepository, boardLikeRepository, reportRepository, messageRepository, replyRepository, boardRepository, userRepository);
        inOrder.verify(notificationRepository).deleteByReceiverId(1);
        inOrder.verify(boardLikeRepository).deleteByUserId(1);
        inOrder.verify(reportRepository).detachReporter(1);
        inOrder.verify(reportRepository).detachReportedUser(1);
        inOrder.verify(reportRepository).detachProcessedBy(1);
        inOrder.verify(messageRepository).detachSender(1);
        inOrder.verify(messageRepository).detachReceiver(1);
        inOrder.verify(replyRepository).detachUser(1);
        inOrder.verify(boardRepository).detachUser(1);
        inOrder.verify(userRepository).deleteById(1);

        // 게시글과 댓글 행 자체는 연쇄 삭제되지 않음을 보장
        verify(boardRepository, never()).deleteAll(any());
        verify(boardRepository, never()).deleteById(anyInt());
        verify(replyRepository, never()).deleteById(anyInt());
    }

    @Test
    void 카카오회원_이메일에_언더바가_있어도_회원번호를_추출해_Unlink후_익명화_탈퇴한다() {
        User kakaoUser = User.builder()
                .id(2)
                .username("ab_cd@kakao.com_987654321")
                .oauth("kakao")
                .build();
        when(userRepository.findById(2)).thenReturn(Optional.of(kakaoUser));
        doNothing().when(userService).unlinkKakaoUser(987654321L);

        userService.withdraw(2, "");

        InOrder inOrder = inOrder(userService, notificationRepository, boardLikeRepository, reportRepository, messageRepository, replyRepository, boardRepository, userRepository);
        inOrder.verify(userService).unlinkKakaoUser(987654321L);
        inOrder.verify(notificationRepository).deleteByReceiverId(2);
        inOrder.verify(boardLikeRepository).deleteByUserId(2);
        inOrder.verify(reportRepository).detachReporter(2);
        inOrder.verify(reportRepository).detachReportedUser(2);
        inOrder.verify(reportRepository).detachProcessedBy(2);
        inOrder.verify(messageRepository).detachSender(2);
        inOrder.verify(messageRepository).detachReceiver(2);
        inOrder.verify(replyRepository).detachUser(2);
        inOrder.verify(boardRepository).detachUser(2);
        inOrder.verify(userRepository).deleteById(2);
    }

    @Test
    void 카카오_Unlink_실패시_DB_익명화나_회원삭제가_실행되지_않는다() {
        User kakaoUser = User.builder()
                .id(2)
                .username("test@kakao.com_12345")
                .oauth("kakao")
                .build();
        when(userRepository.findById(2)).thenReturn(Optional.of(kakaoUser));
        doThrow(new RuntimeException("Kakao API error")).when(userService).unlinkKakaoUser(12345L);

        assertThatThrownBy(() -> userService.withdraw(2, ""))
                .isInstanceOf(RuntimeException.class);

        verify(notificationRepository, never()).deleteByReceiverId(anyInt());
        verify(boardLikeRepository, never()).deleteByUserId(anyInt());
        verify(replyRepository, never()).detachUser(anyInt());
        verify(boardRepository, never()).detachUser(anyInt());
        verify(userRepository, never()).deleteById(anyInt());
    }
}
