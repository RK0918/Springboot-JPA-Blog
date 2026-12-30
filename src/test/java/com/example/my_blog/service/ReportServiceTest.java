package com.example.my_blog.service;

import com.example.my_blog.dto.ReportCreateRequestDto;
import com.example.my_blog.model.Board;
import com.example.my_blog.model.Category;
import com.example.my_blog.model.Message;
import com.example.my_blog.model.Reply;
import com.example.my_blog.model.Report;
import com.example.my_blog.model.User;
import com.example.my_blog.repository.BoardLikeRepository;
import com.example.my_blog.repository.BoardRepository;
import com.example.my_blog.repository.MessageRepository;
import com.example.my_blog.repository.NotificationRepository;
import com.example.my_blog.repository.ReplyRepository;
import com.example.my_blog.repository.ReportRepository;
import com.example.my_blog.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock
    private ReportRepository reportRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private BoardRepository boardRepository;
    @Mock
    private BoardLikeRepository boardLikeRepository;
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private ReplyRepository replyRepository;
    @Mock
    private MessageRepository messageRepository;

    @InjectMocks
    private ReportService reportService;

    @Test
    void 타인의_게시글_신고시_스냅샷과_함께_대기_상태로_저장된다() {
        User reporter = User.builder().id(1).username("u1").nickname("신고자").build();
        User writer = User.builder().id(2).username("u2").nickname("작성자").build();
        Category normal = Category.builder().id(2).name("자유게시판").adminOnly(false).build();
        Board board = Board.builder().id(10).title("광고 스팸 글입니다").user(writer).category(normal).build();

        when(reportRepository.existsByReporterIdAndTargetTypeAndTargetId(1, "BOARD", 10)).thenReturn(false);
        when(userRepository.findById(1)).thenReturn(Optional.of(reporter));
        when(boardRepository.findById(10)).thenReturn(Optional.of(board));
        when(reportRepository.save(any(Report.class))).thenAnswer(inv -> inv.getArgument(0));

        Report saved = reportService.createReport(1, new ReportCreateRequestDto("board", 10, "spam", "  도배글  "));

        assertThat(saved.getTargetType()).isEqualTo("BOARD");
        assertThat(saved.getTargetId()).isEqualTo(10);
        assertThat(saved.getTargetAuthorName()).isEqualTo("작성자");
        assertThat(saved.getTargetPreview()).isEqualTo("광고 스팸 글입니다");
        assertThat(saved.getReason()).isEqualTo("SPAM");
        assertThat(saved.getDetail()).isEqualTo("도배글");
        assertThat(saved.getStatus()).isEqualTo("PENDING");
    }

    @Test
    void 본인_글과_공지사항과_중복신고와_기타_상세공란은_거부된다() {
        User reporter = User.builder().id(1).username("u1").nickname("유저1").build();
        Category notice = Category.builder().id(1).name("공지사항").adminOnly(true).build();
        Category normal = Category.builder().id(2).name("자유게시판").adminOnly(false).build();

        // 기타 사유에 상세 설명 누락
        assertThatThrownBy(() -> reportService.createReport(1, new ReportCreateRequestDto("BOARD", 10, "ETC", "   ")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("기타 사유를 선택한 경우 상세 내용을 입력해주세요.");

        // 중복 신고
        when(reportRepository.existsByReporterIdAndTargetTypeAndTargetId(1, "BOARD", 10)).thenReturn(true);
        assertThatThrownBy(() -> reportService.createReport(1, new ReportCreateRequestDto("BOARD", 10, "SPAM", "")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 신고한 콘텐츠입니다.");

        // 공지사항 신고 불가
        when(reportRepository.existsByReporterIdAndTargetTypeAndTargetId(1, "BOARD", 11)).thenReturn(false);
        when(userRepository.findById(1)).thenReturn(Optional.of(reporter));
        when(boardRepository.findById(11)).thenReturn(Optional.of(Board.builder().id(11).title("공지").category(notice).build()));
        assertThatThrownBy(() -> reportService.createReport(1, new ReportCreateRequestDto("BOARD", 11, "SPAM", "")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("공지사항은 신고할 수 없습니다.");

        // 본인 게시글 자가 신고 불가
        when(reportRepository.existsByReporterIdAndTargetTypeAndTargetId(1, "BOARD", 12)).thenReturn(false);
        when(boardRepository.findById(12)).thenReturn(Optional.of(Board.builder().id(12).title("내글").user(reporter).category(normal).build()));
        assertThatThrownBy(() -> reportService.createReport(1, new ReportCreateRequestDto("BOARD", 12, "ABUSE", "")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("본인이 작성한 게시글은 신고할 수 없습니다.");

        verify(reportRepository, never()).save(any());
    }

    @Test
    void 타인의_쪽지를_ID추측으로_신고하면_403_예외가_발생하고_수신자_본인만_신고할_수_있다() {
        User sender = User.builder().id(2).username("u2").nickname("발신자").build();
        User receiver = User.builder().id(3).username("u3").nickname("수신자").build();
        User intruder = User.builder().id(9).username("u9").nickname("제3자").build();
        Message dm = Message.builder().id(50).sender(sender).receiver(receiver).content("욕설 쪽지").deletedByReceiver(false).build();

        // 제3자 IDOR 시도 -> 403
        when(reportRepository.existsByReporterIdAndTargetTypeAndTargetId(9, "MESSAGE", 50)).thenReturn(false);
        when(userRepository.findById(9)).thenReturn(Optional.of(intruder));
        when(messageRepository.findDetailById(50)).thenReturn(Optional.of(dm));
        assertThatThrownBy(() -> reportService.createReport(9, new ReportCreateRequestDto("MESSAGE", 50, "ABUSE", "")))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("해당 쪽지를 신고할 권한이 없습니다.");

        // 발신자 자가 신고 -> 400
        when(reportRepository.existsByReporterIdAndTargetTypeAndTargetId(2, "MESSAGE", 50)).thenReturn(false);
        when(userRepository.findById(2)).thenReturn(Optional.of(sender));
        assertThatThrownBy(() -> reportService.createReport(2, new ReportCreateRequestDto("MESSAGE", 50, "ABUSE", "")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("본인이 보낸 쪽지는 신고할 수 없습니다.");

        // 실제 수신자 신고 -> 성공
        when(reportRepository.existsByReporterIdAndTargetTypeAndTargetId(3, "MESSAGE", 50)).thenReturn(false);
        when(userRepository.findById(3)).thenReturn(Optional.of(receiver));
        when(reportRepository.save(any(Report.class))).thenAnswer(inv -> inv.getArgument(0));
        Report saved = reportService.createReport(3, new ReportCreateRequestDto("MESSAGE", 50, "ABUSE", ""));
        assertThat(saved.getTargetType()).isEqualTo("MESSAGE");
        assertThat(saved.getTargetAuthorName()).isEqualTo("발신자");
        assertThat(saved.getTargetPreview()).isEqualTo("욕설 쪽지");
    }

    @Test
    void 타인의_댓글_신고와_관리자_삭제후처리_및_기각이_정상_동작한다() {
        User reporter = User.builder().id(1).username("u1").nickname("신고자").build();
        User author = User.builder().id(2).username("u2").nickname("댓글러").build();
        User admin = User.builder().id(99).username("admin").nickname("관리자").build();
        Reply reply = Reply.builder().id(30).user(author).content("악성 댓글").build();

        when(reportRepository.existsByReporterIdAndTargetTypeAndTargetId(1, "REPLY", 30)).thenReturn(false);
        when(userRepository.findById(1)).thenReturn(Optional.of(reporter));
        when(replyRepository.findById(30)).thenReturn(Optional.of(reply));
        when(reportRepository.save(any(Report.class))).thenAnswer(inv -> inv.getArgument(0));

        Report replyReport = reportService.createReport(1, new ReportCreateRequestDto("REPLY", 30, "ABUSE", ""));
        assertThat(replyReport.getTargetPreview()).isEqualTo("악성 댓글");

        // 관리자: 게시글 삭제 후 일괄 처리 완료
        Report boardReport = Report.builder().id(5).targetType("BOARD").targetId(10).status("PENDING").build();
        Board board = Board.builder().id(10).title("문제 글").build();
        when(reportRepository.findById(5)).thenReturn(Optional.of(boardReport));
        when(userRepository.findById(99)).thenReturn(Optional.of(admin));
        when(boardRepository.findById(10)).thenReturn(Optional.of(board));

        reportService.resolveReport(5, 99, true);

        verify(notificationRepository).deleteByBoardId(10);
        verify(boardLikeRepository).deleteByBoardId(10);
        verify(boardRepository).delete(board);
        verify(reportRepository).markPendingByTarget(eq("BOARD"), eq(10), eq("RESOLVED"), eq(admin), any());

        // 관리자: 기각 후 재처리 차단
        Report dismissTarget = Report.builder().id(6).targetType("REPLY").targetId(30).status("PENDING").build();
        when(reportRepository.findById(6)).thenReturn(Optional.of(dismissTarget));
        reportService.dismissReport(6, 99);
        assertThat(dismissTarget.getStatus()).isEqualTo("DISMISSED");
        assertThat(dismissTarget.getProcessedBy()).isEqualTo(admin);

        assertThatThrownBy(() -> reportService.dismissReport(6, 99))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 처리된 신고입니다.");
    }
}
