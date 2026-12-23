package com.example.my_blog.repository;

import com.example.my_blog.model.BoardLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BoardLikeRepository extends JpaRepository<BoardLike, Integer> {

    Optional<BoardLike> findByBoardIdAndUserId(int boardId, int userId);

    boolean existsByBoardIdAndUserId(int boardId, int userId);

    long countByBoardId(int boardId);

    // 목록 페이지에서 N+1 없이 게시글별 추천수를 한 번에 집계
    @Query("SELECT bl.board.id, COUNT(bl) FROM BoardLike bl WHERE bl.board.id IN :boardIds GROUP BY bl.board.id")
    List<Object[]> countGroupByBoardIds(@Param("boardIds") List<Integer> boardIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM BoardLike bl WHERE bl.board.id = :boardId")
    void deleteByBoardId(@Param("boardId") int boardId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM BoardLike bl WHERE bl.user.id = :userId")
    void deleteByUserId(@Param("userId") int userId);
}
