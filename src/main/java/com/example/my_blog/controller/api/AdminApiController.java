package com.example.my_blog.controller.api;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.dto.ResponseDto;
import com.example.my_blog.model.Category;
import com.example.my_blog.service.AdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminApiController {

    private final AdminService adminService;

    @PostMapping("/api/admin/categories")
    public ResponseDto<Integer> createCategory(@RequestBody Category category) {
        adminService.관리자_카테고리생성(category.getName(), category.isAdminOnly());
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @DeleteMapping("/api/admin/categories/{id}")
    public ResponseDto<Integer> deleteCategory(@PathVariable int id) {
        adminService.관리자_카테고리삭제(id);
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @DeleteMapping("/api/admin/boards/{id}")
    public ResponseDto<Integer> deleteBoard(@PathVariable int id) {
        adminService.관리자_게시글삭제(id);
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @DeleteMapping("/api/admin/replies/{id}")
    public ResponseDto<Integer> deleteReply(@PathVariable int id) {
        adminService.관리자_댓글삭제(id);
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @DeleteMapping("/api/admin/users/{id}")
    public ResponseDto<Integer> forceWithdrawUser(
            @PathVariable int id,
            @AuthenticationPrincipal PrincipalDetail principal) {
        adminService.관리자_유저강제탈퇴(id, principal.getUser().getId());
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }
}
