package com.example.my_blog.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.sql.Timestamp;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "Report",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_report_unique",
                columnNames = {"reporterId", "targetType", "targetId"}
        )
)
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    // 신고자 탈퇴 시에도 신고 이력 보존을 위해 NULL 허용 (SET NULL 익명화)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reporterId")
    private User reporter;

    // 피신고자 탈퇴 시에도 신고 이력 보존을 위해 NULL 허용
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reportedUserId")
    private User reportedUser;

    @Column(nullable = false, length = 20)
    private String targetType; // BOARD, REPLY, MESSAGE

    // 원본 삭제 후에도 감사 이력이 깨지지 않도록 FK 대신 논리 ID + 스냅샷으로 보존
    @Column(nullable = false)
    private int targetId;

    @Column(length = 60)
    private String targetAuthorName;

    @Column(length = 300)
    private String targetPreview;

    @Column(nullable = false, length = 30)
    private String reason; // SPAM, ABUSE, OBSCENE, PRIVACY, ETC

    @Column(length = 300)
    private String detail;

    @Column(nullable = false, length = 20)
    private String status; // PENDING, RESOLVED, DISMISSED

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "processedById")
    private User processedBy;

    private Timestamp processedAt;

    @CreationTimestamp
    private Timestamp createDate;

    @Transient
    @JsonIgnore
    public String getTargetTypeLabel() {
        if ("BOARD".equals(targetType)) return "게시글";
        if ("REPLY".equals(targetType)) return "댓글";
        if ("MESSAGE".equals(targetType)) return "쪽지";
        return targetType;
    }

    @Transient
    @JsonIgnore
    public String getReasonLabel() {
        if ("SPAM".equals(reason)) return "스팸·도배";
        if ("ABUSE".equals(reason)) return "욕설·비방";
        if ("OBSCENE".equals(reason)) return "음란·부적절";
        if ("PRIVACY".equals(reason)) return "개인정보 노출";
        if ("ETC".equals(reason)) return "기타";
        return reason;
    }

    @Transient
    @JsonIgnore
    public String getStatusLabel() {
        if ("PENDING".equals(status)) return "대기";
        if ("RESOLVED".equals(status)) return "처리완료";
        if ("DISMISSED".equals(status)) return "기각";
        return status;
    }
}
