package com.example.my_blog.repository;

import com.example.my_blog.dto.ReplySaveRequestDto;
import com.example.my_blog.model.Reply;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


public interface ReplyRepository extends JpaRepository<Reply, Integer> {

    // 인터페이스에선 public 생략가능


    // 네이티브 쿼리 작성 -> 영속화할 필요가 없어짐
    @Modifying
    @Query(value = "INSERT INTO reply(userId, boardId, content, createDate) VALUES(?1,?2,?3, now())", nativeQuery = true)
    int mSave(int userId, int boardId, String content); // 업데이트된 행의 개수를 리턴해줌.


    // 회원탈퇴 시 댓글은 보존하고 작성자 FK만 NULL로 익명화 (1차 캐시 동기화 포함)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Reply r SET r.user = null WHERE r.user.id = :userId")
    void detachUser(@Param("userId") int userId);

}
