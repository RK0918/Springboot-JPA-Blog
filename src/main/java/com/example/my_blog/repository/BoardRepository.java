package com.example.my_blog.repository;

import com.example.my_blog.model.Board;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

// jsp로 치면 -> DAO (Data Access Object)
// bean으로 등록이 되나요 ? -> 스프링에서 ioc에서 객체로 가지고 있나요 ?
// -> 자동으로 bean등록이 된다. -> @Repository -> 해당 어노테이션이 생략가능
public interface BoardRepository extends JpaRepository<Board, Integer> {
    Page<Board> findByCategoryId(int categoryId, Pageable pageable);

    Page<Board> findByCategoryIdAndTitleContaining(int categoryId, String keyword, Pageable pageable);

    @Query("SELECT b FROM Board b WHERE b.category.id = :categoryId " +
            "AND (b.title LIKE CONCAT('%', :keyword, '%') OR b.content LIKE CONCAT('%', :keyword, '%'))")
    Page<Board> searchByCategoryIdAndTitleOrContent(
            @Param("categoryId") int categoryId,
            @Param("keyword") String keyword,
            Pageable pageable);

    // 닉네임 검색 시 카카오 회원의 username(이메일 포함 가능)은 노출·매칭되지 않도록 방어
    @Query("SELECT b FROM Board b JOIN b.user u WHERE b.category.id = :categoryId " +
            "AND ((u.nickname IS NOT NULL AND u.nickname <> '' AND u.nickname LIKE CONCAT('%', :keyword, '%')) " +
            "OR ((u.nickname IS NULL OR u.nickname = '') AND (u.oauth IS NULL OR u.oauth <> 'kakao') AND u.username LIKE CONCAT('%', :keyword, '%')))")
    Page<Board> searchByCategoryIdAndNickname(
            @Param("categoryId") int categoryId,
            @Param("keyword") String keyword,
            Pageable pageable);

    // 공지사항 전용 목록 조회: 분류(전체/알림/긴급 공지) + 검색(제목/제목+내용/닉네임), 긴급 공지 상단 우선 정렬
    @Query(value = "SELECT b FROM Board b LEFT JOIN b.user u " +
            "WHERE b.category.id = :categoryId " +
            "AND (:noticeType = '' " +
            "     OR (:noticeType = '알림' AND (b.noticeType = '알림' OR b.noticeType IS NULL OR b.noticeType = '')) " +
            "     OR (:noticeType <> '알림' AND b.noticeType = :noticeType)) " +
            "AND (:keyword = '' " +
            "     OR (:searchType = 'title' AND b.title LIKE CONCAT('%', :keyword, '%')) " +
            "     OR (:searchType = 'titleContent' AND (b.title LIKE CONCAT('%', :keyword, '%') OR b.content LIKE CONCAT('%', :keyword, '%'))) " +
            "     OR (:searchType = 'nickname' AND u IS NOT NULL AND (" +
            "           (u.nickname IS NOT NULL AND u.nickname <> '' AND u.nickname LIKE CONCAT('%', :keyword, '%')) " +
            "           OR ((u.nickname IS NULL OR u.nickname = '') AND (u.oauth IS NULL OR u.oauth <> 'kakao') AND u.username LIKE CONCAT('%', :keyword, '%'))" +
            "        ))) " +
            "ORDER BY CASE WHEN b.noticeType = '긴급 공지' THEN 0 ELSE 1 END ASC, b.id DESC",
            countQuery = "SELECT COUNT(b) FROM Board b LEFT JOIN b.user u " +
                    "WHERE b.category.id = :categoryId " +
                    "AND (:noticeType = '' " +
                    "     OR (:noticeType = '알림' AND (b.noticeType = '알림' OR b.noticeType IS NULL OR b.noticeType = '')) " +
                    "     OR (:noticeType <> '알림' AND b.noticeType = :noticeType)) " +
                    "AND (:keyword = '' " +
                    "     OR (:searchType = 'title' AND b.title LIKE CONCAT('%', :keyword, '%')) " +
                    "     OR (:searchType = 'titleContent' AND (b.title LIKE CONCAT('%', :keyword, '%') OR b.content LIKE CONCAT('%', :keyword, '%'))) " +
                    "     OR (:searchType = 'nickname' AND u IS NOT NULL AND (" +
                    "           (u.nickname IS NOT NULL AND u.nickname <> '' AND u.nickname LIKE CONCAT('%', :keyword, '%')) " +
                    "           OR ((u.nickname IS NULL OR u.nickname = '') AND (u.oauth IS NULL OR u.oauth <> 'kakao') AND u.username LIKE CONCAT('%', :keyword, '%'))" +
                    "        )))")
    Page<Board> searchNotices(
            @Param("categoryId") int categoryId,
            @Param("noticeType") String noticeType,
            @Param("searchType") String searchType,
            @Param("keyword") String keyword,
            Pageable pageable);

    // 통합검색(전체 게시판): 제목 / 제목+내용 / 닉네임
    Page<Board> findByTitleContaining(String keyword, Pageable pageable);

    @Query("SELECT b FROM Board b WHERE b.title LIKE CONCAT('%', :keyword, '%') OR b.content LIKE CONCAT('%', :keyword, '%')")
    Page<Board> searchAllByTitleOrContent(@Param("keyword") String keyword, Pageable pageable);

    @Query("SELECT b FROM Board b JOIN b.user u " +
            "WHERE (u.nickname IS NOT NULL AND u.nickname <> '' AND u.nickname LIKE CONCAT('%', :keyword, '%')) " +
            "OR ((u.nickname IS NULL OR u.nickname = '') AND (u.oauth IS NULL OR u.oauth <> 'kakao') AND u.username LIKE CONCAT('%', :keyword, '%'))")
    Page<Board> searchAllByNickname(@Param("keyword") String keyword, Pageable pageable);

    // 메인 페이지 구름 랜덤 추천용: 후보 ID만 경량 조회해 @Lob 본문 전체 로딩을 피하고 선택된 최대 3건만 상세 로드
    @Query("SELECT b.id FROM Board b " +
            "WHERE b.category IS NOT NULL AND b.category.adminOnly = false " +
            "AND (SELECT COUNT(bl) FROM BoardLike bl WHERE bl.board = b) >= :minLikes")
    List<Integer> findBoardIdsWithMinLikes(@Param("minLikes") long minLikes);

    // 메인 추천글 폴백용: 추천 10+ 글이 없을 때 최근 7일 내 추천 1개 이상 게시글을 추천순·최신순으로 조회
    @Query("SELECT b FROM Board b " +
            "WHERE b.category IS NOT NULL AND b.category.adminOnly = false " +
            "AND b.createDate >= :since " +
            "AND (SELECT COUNT(bl) FROM BoardLike bl WHERE bl.board = b) > 0 " +
            "ORDER BY (SELECT COUNT(bl) FROM BoardLike bl WHERE bl.board = b) DESC, b.id DESC")
    List<Board> findRecentPopularBoards(@Param("since") Timestamp since, Pageable pageable);

    // 메인 페이지에서 각 카테고리별 최신 글 5개씩 일괄 조회 (카테고리 수에 비례하는 반복 쿼리 제거, PK 조인으로 @Lob 정렬 비용 회피)
    @Query(value = "SELECT b.* FROM Board b " +
            "JOIN (" +
            "  SELECT id, ROW_NUMBER() OVER (PARTITION BY categoryId ORDER BY id DESC) AS rn " +
            "  FROM Board " +
            "  WHERE categoryId IN (:categoryIds)" +
            ") ranked ON b.id = ranked.id " +
            "WHERE ranked.rn <= 5 " +
            "ORDER BY b.id DESC",
            nativeQuery = true)
    List<Board> findTop5ByCategoryIds(@Param("categoryIds") List<Integer> categoryIds);

    // 공지사항 NEW 배지 판별용 최신 공지 1건 조회
    Optional<Board> findTop1ByCategoryIdOrderByIdDesc(int categoryId);

    // MySQL ONLY_FULL_GROUP_BY와 충돌 없도록 GROUP BY 대신 서브쿼리로 추천 1건 이상 게시글을 추천수 내림차순 조회
    @Query(value = "SELECT b FROM Board b " +
            "WHERE b.category.id = :categoryId " +
            "AND (SELECT COUNT(bl) FROM BoardLike bl WHERE bl.board = b) > 0 " +
            "ORDER BY (SELECT COUNT(bl) FROM BoardLike bl WHERE bl.board = b) DESC, b.id DESC",
            countQuery = "SELECT COUNT(b) FROM Board b " +
                    "WHERE b.category.id = :categoryId " +
                    "AND EXISTS (SELECT 1 FROM BoardLike bl WHERE bl.board = b)")
    Page<Board> findPopularByCategoryId(@Param("categoryId") int categoryId, Pageable pageable);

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



