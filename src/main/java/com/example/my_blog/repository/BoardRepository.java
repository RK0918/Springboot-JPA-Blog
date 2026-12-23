package com.example.my_blog.repository;

import com.example.my_blog.model.Board;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

// jsp로 치면 -> DAO (Data Access Object)
// bean으로 등록이 되나요 ? -> 스프링에서 ioc에서 객체로 가지고 있나요 ?
// -> 자동으로 bean등록이 된다. -> @Repository -> 해당 어노테이션이 생략가능
public interface BoardRepository extends JpaRepository<Board, Integer> {
    Page<Board> findByCategoryId(int categoryId, Pageable pageable);

    // 메인 페이지에서 각 카테고리별 최신 글 5개씩 미리보기 노출
    List<Board> findTop5ByCategoryIdOrderByIdDesc(int categoryId);

    // 회원탈퇴 시 게시글은 보존하고 작성자 FK만 NULL로 익명화 (1차 캐시 동기화 포함)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Board b SET b.user = null WHERE b.user.id = :userId")
    void detachUser(@Param("userId") int userId);

    // 카테고리 삭제 시 게시글은 보존하고 카테고리 FK만 NULL로 분리
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Board b SET b.category = null WHERE b.category.id = :categoryId")
    void detachCategory(@Param("categoryId") int categoryId);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE Board b SET b.count = b.count +1 WHERE b.id = :id")
    void increaseCount(@Param("id") int id);
}



