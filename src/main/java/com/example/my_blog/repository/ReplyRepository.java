package com.example.my_blog.repository;

import com.example.my_blog.model.Reply;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.sql.Timestamp;
import java.util.List;

public interface ReplyRepository extends JpaRepository<Reply, Integer> {

    // Linux MySQL(lower_case_table_names=0) 대소문자 일치 + DB UTC now() 대신 JVM(KST) Timestamp 저장으로 게시글과 시각 통일
    @Modifying
    @Query(value = "INSERT INTO Reply(userId, boardId, content, createDate) VALUES(?1,?2,?3,?4)", nativeQuery = true)
    int mSave(int userId, int boardId, String content, Timestamp createDate);

    // 목록 화면 댓글 수 일괄 집계 (Board.replys LAZY 전환 후 N+1 및 전체 댓글 로딩 방지)
    @Query("SELECT r.board.id, COUNT(r) FROM Reply r WHERE r.board.id IN :boardIds GROUP BY r.board.id")
    List<Object[]> countGroupByBoardIds(@Param("boardIds") List<Integer> boardIds);

    // 회원탈퇴 시 댓글은 보존하고 작성자 FK만 NULL로 익명화 (1차 캐시 동기화 포함)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Reply r SET r.user = null WHERE r.user.id = :userId")
    void detachUser(@Param("userId") int userId);

}
