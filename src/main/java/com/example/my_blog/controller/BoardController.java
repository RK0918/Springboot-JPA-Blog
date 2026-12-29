package com.example.my_blog.controller;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.model.Board;
import com.example.my_blog.model.Category;
import com.example.my_blog.model.RoleType;
import com.example.my_blog.service.BoardService;
import com.example.my_blog.util.ViewCountGuard;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.ArrayList;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class BoardController {

    private final BoardService boardService;
    private final ViewCountGuard viewCountGuard;

    @GetMapping("/boards")
    public String categories(Model model) {
        // 게시판 목록 페이지에서는 공지사항을 제외하고 일반 게시판만 노출
        var normalCategories = boardService.getAllCategories().stream()
                .filter(c -> !c.isAdminOnly())
                .toList();
        model.addAttribute("categories", normalCategories);
        return "board/categories";
    }

    @GetMapping({"", "/"})
    public String index(Model model) {
        var allCategories = boardService.getAllCategories();
        var normalCategories = allCategories.stream().filter(c -> !c.isAdminOnly()).toList();
        var noticeCategory = allCategories.stream().filter(Category::isAdminOnly).findFirst().orElse(null);

        var cloudRandomBoards = boardService.getRandomPopularBoards(10, 3);
        var boardsByCategory = boardService.getLatestBoardsByCategory(normalCategories);
        List<Board> homeBoards = new ArrayList<>(cloudRandomBoards);
        boardsByCategory.values().forEach(homeBoards::addAll);

        model.addAttribute("categories", normalCategories);
        model.addAttribute("noticeCategory", noticeCategory);
        model.addAttribute("latestNoticeId",
                noticeCategory != null ? boardService.getLatestNoticeId(noticeCategory.getId()) : null);
        model.addAttribute("cloudRandomBoards", cloudRandomBoards);
        model.addAttribute("boardsByCategory", boardsByCategory);
        model.addAttribute("replyCounts", boardService.getReplyCountsByBoards(homeBoards));
        return "index";
    }

    private String normalizeSearchType(String searchType) {
        if ("titleContent".equals(searchType) || "nickname".equals(searchType)) {
            return searchType;
        }
        return "title";
    }

    private String normalizeNoticeType(String noticeType) {
        if (BoardService.NOTICE_TYPE_NORMAL.equals(noticeType)
                || BoardService.NOTICE_TYPE_URGENT.equals(noticeType)) {
            return noticeType;
        }
        return "";
    }

    // 전체 게시판 통합검색 페이지: 제목 / 제목+내용 / 닉네임
    @GetMapping("/board/search")
    public String searchBoards(
            @RequestParam(required = false, defaultValue = "title") String searchType,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable,
            Model model) {
        String normalizedType = normalizeSearchType(searchType);
        String trimmedKeyword = (keyword == null) ? "" : keyword.trim();
        var boards = boardService.searchAllBoards(normalizedType, trimmedKeyword, pageable);

        model.addAttribute("globalSearchType", normalizedType);
        model.addAttribute("globalKeyword", trimmedKeyword);
        model.addAttribute("boards", boards);
        model.addAttribute("likeCounts", boardService.getLikeCountsByBoards(boards.getContent()));
        model.addAttribute("replyCounts", boardService.getReplyCountsByBoards(boards.getContent()));
        return "board/search";
    }

    // 개별 카테고리(공지사항은 전용 테이블 화면) 페이지: 페이지당 최대 20개 노출 + 분류/검색
    @GetMapping("/board/category/{categoryId}")
    public String categoryBoards(
            @PathVariable int categoryId,
            @RequestParam(required = false) String noticeType,
            @RequestParam(required = false, defaultValue = "title") String searchType,
            @RequestParam(required = false) String keyword,
            @AuthenticationPrincipal PrincipalDetail principal,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable,
            Model model) {
        Category category = boardService.getCategory(categoryId);
        boolean isAdmin = (principal != null && principal.getUser().getRole() == RoleType.ADMIN);
        boolean canWrite = (!category.isAdminOnly() || isAdmin);
        String normalizedType = normalizeSearchType(searchType);
        String trimmedKeyword = (keyword == null) ? "" : keyword.trim();

        if (category.isAdminOnly()) {
            String normalizedNoticeType = normalizeNoticeType(noticeType);
            var boards = boardService.searchNotices(categoryId, normalizedNoticeType, normalizedType, trimmedKeyword, pageable);
            model.addAttribute("category", category);
            model.addAttribute("canWrite", canWrite);
            model.addAttribute("latestNoticeId", boardService.getLatestNoticeId(categoryId));
            model.addAttribute("noticeType", normalizedNoticeType);
            model.addAttribute("searchType", normalizedType);
            model.addAttribute("keyword", trimmedKeyword);
            model.addAttribute("boards", boards);
            return "board/notice";
        }

        var boards = boardService.searchBoardsByCategory(categoryId, normalizedType, trimmedKeyword, pageable);

        model.addAttribute("category", category);
        model.addAttribute("canWrite", canWrite);
        model.addAttribute("latestNoticeId", null);
        model.addAttribute("searchType", normalizedType);
        model.addAttribute("keyword", trimmedKeyword);
        model.addAttribute("boards", boards);
        model.addAttribute("likeCounts", boardService.getLikeCountsByBoards(boards.getContent()));
        model.addAttribute("replyCounts", boardService.getReplyCountsByBoards(boards.getContent()));
        return "board/category";
    }

    // 카테고리별 오늘의 인기글 전용 페이지: 공지사항은 인기글 없이 일반 목록으로 리다이렉트
    @GetMapping("/board/category/{categoryId}/popular")
    public String categoryPopularBoards(
            @PathVariable int categoryId,
            @PageableDefault(size = 20) Pageable pageable,
            Model model) {
        Category category = boardService.getCategory(categoryId);
        if (category.isAdminOnly()) {
            return "redirect:/board/category/" + categoryId;
        }
        var boards = boardService.getPopularBoardsByCategory(categoryId, pageable);

        model.addAttribute("category", category);
        model.addAttribute("boards", boards);
        model.addAttribute("likeCounts", boardService.getLikeCountsByBoards(boards.getContent()));
        model.addAttribute("replyCounts", boardService.getReplyCountsByBoards(boards.getContent()));
        return "board/popular";
    }

    @GetMapping("/board/{id}")
    public String findById(
            @PathVariable int id,
            @AuthenticationPrincipal PrincipalDetail principal,
            HttpServletRequest request,
            HttpServletResponse response,
            Model model) {
        Board board = boardService.getBoardDetail(id);
        if (viewCountGuard.markAndCheckShouldIncrease(id, request, response)) {
            boardService.increaseViewCount(id);
            board.setCount(board.getCount() + 1);
        }
        Integer loginUserId = (principal != null) ? principal.getUser().getId() : null;
        if (loginUserId != null) {
            // 해당 게시글에 대한 미읽음 알림은 글을 열어보는 즉시 자동 읽음 처리
            boardService.markBoardNotificationsRead(id, loginUserId);
        }
        model.addAttribute("board", board);
        model.addAttribute("likeCount", boardService.getLikeCount(id));
        model.addAttribute("liked", boardService.hasUserLiked(id, loginUserId));
        model.addAttribute("isLoggedIn", principal != null);
        return "board/detail";
    }

    @GetMapping("/board/{id}/updateForm")
    public String updateForm(@PathVariable int id, Model model) {
        model.addAttribute("board", boardService.getBoardDetail(id));
        return "board/updateForm";
    }

    // USER 권한이 필요 (진입한 카테고리를 고정 표시, 선택 불가)
    @GetMapping("/board/saveForm")
    public String saveForm(
            @RequestParam(required = false) Integer categoryId,
            @AuthenticationPrincipal PrincipalDetail principal,
            Model model) {
        var writableCategories = boardService.getWritableCategories(principal != null ? principal.getUser() : null);
        Category targetCategory = null;
        if (categoryId != null) {
            targetCategory = writableCategories.stream()
                    .filter(c -> c.getId() == categoryId)
                    .findFirst()
                    .orElse(null);
        }
        if (targetCategory == null && !writableCategories.isEmpty()) {
            // 카테고리 미지정 진입 시 일반 게시판(비공지)을 기본으로 자동 지정
            targetCategory = writableCategories.stream()
                    .filter(c -> !c.isAdminOnly())
                    .findFirst()
                    .orElse(writableCategories.get(0));
        }
        if (targetCategory == null) {
            return "redirect:/boards";
        }
        model.addAttribute("targetCategory", targetCategory);
        return "board/saveForm";
    }

    // 삭제된 글/게시판으로 뒤로가기·직접 접근 시 raw JSON 대신 깔끔한 안내 화면 반환 (REST API 예외 처리는 유지)
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String handleBoardNotFound(IllegalArgumentException e, Model model) {
        model.addAttribute("message", e.getMessage());
        return "board/notFound";
    }
}
