package com.example.my_blog.repository;

import com.example.my_blog.model.Report;
import com.example.my_blog.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.sql.Timestamp;
import java.util.List;

public interface ReportRepository extends JpaRepository<Report, Integer> {

    boolean existsByReporterIdAndTargetTypeAndTargetId(int reporterId, String targetType, int targetId);

    long countByStatus(String status);

    // 관리자 대시보드용: 미처리(PENDING) 우선 + 최신순 조회 (LEFT JOIN FETCH로 N+1 방지)
    @Query("SELECT r FROM Report r " +
            "LEFT JOIN FETCH r.reporter " +
            "LEFT JOIN FETCH r.reportedUser " +
            "LEFT JOIN FETCH r.processedBy " +
            "ORDER BY CASE WHEN r.status = 'PENDING' THEN 0 ELSE 1 END ASC, r.id DESC")
    List<Report> findAllWithUsersOrderByPendingFirst();

    // 동일 콘텐츠에 누적된 미처리 신고를 한 번에 처리 완료 상태로 동기화
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Report r SET r.status = :status, r.processedBy = :admin, r.processedAt = :processedAt " +
            "WHERE r.targetType = :targetType AND r.targetId = :targetId AND r.status = 'PENDING'")
    int markPendingByTarget(
            @Param("targetType") String targetType,
            @Param("targetId") int targetId,
            @Param("status") String status,
            @Param("admin") User admin,
            @Param("processedAt") Timestamp processedAt);

    // 회원탈퇴 시 신고 이력은 보존하고 사용자 FK만 NULL로 분리
    @Modifying
    @Query("UPDATE Report r SET r.reporter = NULL WHERE r.reporter.id = :userId")
    void detachReporter(@Param("userId") int userId);

    @Modifying
    @Query("UPDATE Report r SET r.reportedUser = NULL WHERE r.reportedUser.id = :userId")
    void detachReportedUser(@Param("userId") int userId);

    @Modifying
    @Query("UPDATE Report r SET r.processedBy = NULL WHERE r.processedBy.id = :userId")
    void detachProcessedBy(@Param("userId") int userId);
}
