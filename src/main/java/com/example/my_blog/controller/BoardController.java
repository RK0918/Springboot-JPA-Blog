package com.example.my_blog.controller;


import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.service.BoardService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

//
@Controller
public class BoardController {


    // 글목록 보기를 위해 BoardService 연결
    @Autowired
    private BoardService boardService;

    // spring에선 data를 가져갈 때, model이 필요 ->Model model
    // model.addAttribute("boards", boardServiice)

    // @PageableDefault의 경우 DummyController 참고
    @GetMapping({"", "/"}) // 아무것도 안적을 때, 슬래쉬(/) 두 가지 경우
    public String index(
            Model model,
            @RequestParam(required = false) Integer categoryId,
            @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        var allCategories = boardService.전체카테고리목록();
        var normalCategories = allCategories.stream().filter(c -> !c.isAdminOnly()).toList();
        var noticeCategory = allCategories.stream().filter(c -> c.isAdminOnly()).findFirst().orElse(null);
        String selectedCategoryName = (categoryId == null)
                ? "전체 글"
                : allCategories.stream()
                        .filter(c -> c.getId() == categoryId)
                        .map(c -> c.getName())
                        .findFirst()
                        .orElse("전체 글");

        model.addAttribute("categories", normalCategories);
        model.addAttribute("noticeCategory", noticeCategory);
        model.addAttribute("selectedCategoryId", categoryId);
        model.addAttribute("selectedCategoryName", selectedCategoryName);
        model.addAttribute("boards", boardService.글목록(categoryId, pageable));
        return "index";
    }

    // 게시물 클릭 -> 게시물 상세보기(fiindById())로 갈 때 조회수 증가 메서드 호출
    @GetMapping("/board/{id}")
    public String findById(@PathVariable int id, Model model) {
        boardService.조회수증가(id);
        model.addAttribute("board", boardService.글상세보기(id));
        return "board/detail";
    }

    @GetMapping("/board/{id}/updateForm")
    public String updateForm(
            @PathVariable int id,
            @AuthenticationPrincipal PrincipalDetail principal,
            Model model) {
        model.addAttribute("board", boardService.글상세보기(id));
        model.addAttribute("categories", boardService.작성가능카테고리목록(principal != null ? principal.getUser() : null));
        return "board/updateForm";
    }

    // USER 권한이 필요
    @GetMapping("/board/saveForm")
    public String saveForm(
            @RequestParam(required = false) Integer categoryId,
            @AuthenticationPrincipal PrincipalDetail principal,
            Model model) {
        model.addAttribute("categories", boardService.작성가능카테고리목록(principal != null ? principal.getUser() : null));
        model.addAttribute("selectedCategoryId", categoryId);
        return "board/saveForm";
    }


}
