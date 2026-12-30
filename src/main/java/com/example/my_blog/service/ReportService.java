package com.example.my_blog.service;

import com.example.my_blog.dto.ReportCreateRequestDto;
import com.example.my_blog.model.Board;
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
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ReportService {

    public static final String TARGET_BOARD = "BOARD";
    public static final String TARGET_REPLY = "REPLY";
    public static final String TARGET_MESSAGE = "MESSAGE";

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_RESOLVED = "RESOLVED";
    public static final String STATUS_DISMISSED = "DISMISSED";

    public static final int MAX_DETAIL_LENGTH = 300;
    private static final int MAX_PREVIEW_LENGTH = 150;
    private static final String WITHDRAWN_USER_NAME = "탈퇴한 유저";

    private static final Set<String> ALLOWED_TARGETS = Set.of(TARGET_BOARD, TARGET_REPLY, TARGET_MESSAGE);
    private static final Set<String> ALLOWED_REASONS = Set.of("SPAM", "ABUSE", "OBSCENE", "PRIVACY", "ETC");

    private final ReportRepository reportRepository;
    private final UserRepository userRepository;
    private final BoardRepository boardRepository;
    private final BoardLikeRepository boardLikeRepository;
    private final NotificationRepository notificationRepository;
    private final ReplyRepository replyRepository;
    private final MessageRepository messageRepository;

    @Transactional
    public Report createReport(int reporterId, ReportCreateRequestDto dto) {
        if (dto == null) {
            throw new IllegalArgumentException("신고 요청 정보가 비어 있습니다.");
        }

        String targetType = normalizeUpper(dto.getTargetType());
        if (!ALLOWED_TARGETS.contains(targetType)) {
            throw new IllegalArgumentException("지원하지 않는 신고 대상 유형입니다.");
        }
        if (dto.getTargetId() <= 0) {
            throw new IllegalArgumentException("올바른 신고 대상이 아닙니다.");
        }

        String reason = normalizeUpper(dto.getReason());
        if (!ALLOWED_REASONS.contains(reason)) {
            throw new IllegalArgumentException("신고 사유를 선택해주세요.");
        }

        String detail = (dto.getDetail() == null) ? "" : dto.getDetail().trim();
        if (detail.length() > MAX_DETAIL_LENGTH) {
            throw new IllegalArgumentException("상세 사유는 최대 " + MAX_DETAIL_LENGTH + "자까지 입력할 수 있습니다.");
        }
        if ("ETC".equals(reason) && detail.isEmpty()) {
            throw new IllegalArgumentException("기타 사유를 선택한 경우 상세 내용을 입력해주세요.");
        }

        if (reportRepository.existsByReporterIdAndTargetTypeAndTargetId(reporterId, targetType, dto.getTargetId())) {
            throw new IllegalArgumentException("이미 신고한 콘텐츠입니다.");
        }

        User reporter = userRepository.findById(reporterId)
                .orElseThrow(() -> new IllegalArgumentException("신고자 정보를 찾을 수 없습니다."));

        User reportedUser;
        String targetAuthorName;
        String targetPreview;

        if (TARGET_BOARD.equals(targetType)) {
            Board board = boardRepository.findById(dto.getTargetId())
                    .orElseThrow(() -> new IllegalArgumentException("존재하지 않거나 이미 삭제된 게시글입니다."));
            if (board.getCategory() != null && board.getCategory().isAdminOnly()) {
                throw new IllegalArgumentException("공지사항은 신고할 수 없습니다.");
            }
            if (board.getUser() != null && board.getUser().getId() == reporterId) {
                throw new IllegalArgumentException("본인이 작성한 게시글은 신고할 수 없습니다.");
            }
            reportedUser = board.getUser();
            targetAuthorName = (reportedUser != null) ? reportedUser.getDisplayName() : WITHDRAWN_USER_NAME;
            targetPreview = abbreviate(board.getTitle());
        } else if (TARGET_REPLY.equals(targetType)) {
            Reply reply = replyRepository.findById(dto.getTargetId())
                    .orElseThrow(() -> new IllegalArgumentException("존재하지 않거나 이미 삭제된 댓글입니다."));
            if (reply.getUser() != null && reply.getUser().getId() == reporterId) {
                throw new IllegalArgumentException("본인이 작성한 댓글은 신고할 수 없습니다.");
            }
            reportedUser = reply.getUser();
            targetAuthorName = (reportedUser != null) ? reportedUser.getDisplayName() : WITHDRAWN_USER_NAME;
            targetPreview = abbreviate(reply.getContent());
        } else {
            Message message = messageRepository.findDetailById(dto.getTargetId())
                    .orElseThrow(() -> new IllegalArgumentException("존재하지 않거나 이미 삭제된 쪽지입니다."));
            if (message.getSender() != null && message.getSender().getId() == reporterId) {
                throw new IllegalArgumentException("본인이 보낸 쪽지는 신고할 수 없습니다.");
            }
            // 타인의 비공개 1:1 쪽지를 ID 추측으로 신고·스냅샷 수집하는 IDOR 공격 차단
            boolean isVisibleReceiver = message.getReceiver() != null
                    && message.getReceiver().getId() == reporterId
                    && !message.isDeletedByReceiver();
            if (!isVisibleReceiver) {
                throw new AccessDeniedException("해당 쪽지를 신고할 권한이 없습니다.");
            }
            reportedUser = message.getSender();
            targetAuthorName = (reportedUser != null) ? reportedUser.getDisplayName() : WITHDRAWN_USER_NAME;
            targetPreview = abbreviate(message.getContent());
        }

        Report report = Report.builder()
                .reporter(reporter)
                .reportedUser(reportedUser)
                .targetType(targetType)
                .targetId(dto.getTargetId())
                .targetAuthorName(targetAuthorName)
                .targetPreview(targetPreview)
                .reason(reason)
                .detail(detail.isEmpty() ? null : detail)
                .status(STATUS_PENDING)
                .build();

        return reportRepository.save(report);
    }

    @Transactional(readOnly = true)
    public List<Report> getAllReportsForAdmin() {
        return reportRepository.findAllWithUsersOrderByPendingFirst();
    }

    @Transactional(readOnly = true)
    public long countPendingReports() {
        return reportRepository.countByStatus(STATUS_PENDING);
    }

    /**
     * 관리자 신고 처리 완료.
     * deleteTarget=true이면 원본 콘텐츠를 삭제하고 동일 대상의 모든 미처리 신고를 함께 처리 완료로 동기화한다.
     */
    @Transactional
    public void resolveReport(int reportId, int adminUserId, boolean deleteTarget) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new IllegalArgumentException("신고 내역을 찾을 수 없습니다."));
        if (!STATUS_PENDING.equals(report.getStatus())) {
            throw new IllegalArgumentException("이미 처리된 신고입니다.");
        }
        User admin = userRepository.findById(adminUserId)
                .orElseThrow(() -> new IllegalArgumentException("관리자 정보를 찾을 수 없습니다."));

        if (deleteTarget) {
            deleteReportedTargetIfPresent(report.getTargetType(), report.getTargetId());
        }

        Timestamp now = Timestamp.from(Instant.now());
        reportRepository.markPendingByTarget(
                report.getTargetType(),
                report.getTargetId(),
                STATUS_RESOLVED,
                admin,
                now);
    }

    @Transactional
    public void dismissReport(int reportId, int adminUserId) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new IllegalArgumentException("신고 내역을 찾을 수 없습니다."));
        if (!STATUS_PENDING.equals(report.getStatus())) {
            throw new IllegalArgumentException("이미 처리된 신고입니다.");
        }
        User admin = userRepository.findById(adminUserId)
                .orElseThrow(() -> new IllegalArgumentException("관리자 정보를 찾을 수 없습니다."));

        report.setStatus(STATUS_DISMISSED);
        report.setProcessedBy(admin);
        report.setProcessedAt(Timestamp.from(Instant.now()));
    }

    private void deleteReportedTargetIfPresent(String targetType, int targetId) {
        if (TARGET_BOARD.equals(targetType)) {
            boardRepository.findById(targetId).ifPresent(board -> {
                notificationRepository.deleteByBoardId(targetId);
                boardLikeRepository.deleteByBoardId(targetId);
                boardRepository.delete(board);
            });
        } else if (TARGET_REPLY.equals(targetType)) {
            replyRepository.findById(targetId).ifPresent(replyRepository::delete);
        } else if (TARGET_MESSAGE.equals(targetType)) {
            messageRepository.findById(targetId).ifPresent(messageRepository::delete);
        }
    }

    private String normalizeUpper(String raw) {
        return (raw == null) ? "" : raw.trim().toUpperCase(Locale.ROOT);
    }

    private String abbreviate(String raw) {
        if (raw == null) {
            return "";
        }
        String compact = raw.replaceAll("\\s+", " ").trim();
        return compact.length() > MAX_PREVIEW_LENGTH
                ? compact.substring(0, MAX_PREVIEW_LENGTH) + "…"
                : compact;
    }
}
