package com.example.my_blog.controller.api;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.dto.ResponseDto;
import com.example.my_blog.model.Category;
import com.example.my_blog.service.AdminService;
import com.example.my_blog.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminApiController {

    private final AdminService adminService;
    private final ReportService reportService;

    @PostMapping("/api/admin/categories")
    public ResponseDto<Integer> createCategory(@RequestBody Category category) {
        adminService.createCategory(category.getName(), category.isAdminOnly());
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @DeleteMapping("/api/admin/categories/{id}")
    public ResponseDto<Integer> deleteCategory(@PathVariable int id) {
        adminService.deleteCategory(id);
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @DeleteMapping("/api/admin/boards/{id}")
    public ResponseDto<Integer> deleteBoard(@PathVariable int id) {
        adminService.deleteBoard(id);
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @DeleteMapping("/api/admin/replies/{id}")
    public ResponseDto<Integer> deleteReply(@PathVariable int id) {
        adminService.deleteReply(id);
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @DeleteMapping("/api/admin/users/{id}")
    public ResponseDto<Integer> forceWithdrawUser(
            @PathVariable int id,
            @AuthenticationPrincipal PrincipalDetail principal) {
        adminService.forceWithdrawUser(id, principal.getUser().getId());
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @PostMapping("/api/admin/reports/{id}/resolve")
    public ResponseDto<String> resolveReport(
            @PathVariable int id,
            @RequestParam(defaultValue = "false") boolean deleteTarget,
            @AuthenticationPrincipal PrincipalDetail principal) {
        reportService.resolveReport(id, principal.getUser().getId(), deleteTarget);
        return new ResponseDto<>(HttpStatus.OK.value(),
                deleteTarget ? "대상 콘텐츠를 삭제하고 신고를 처리 완료했습니다." : "신고를 처리 완료했습니다.");
    }

    @PostMapping("/api/admin/reports/{id}/dismiss")
    public ResponseDto<String> dismissReport(
            @PathVariable int id,
            @AuthenticationPrincipal PrincipalDetail principal) {
        reportService.dismissReport(id, principal.getUser().getId());
        return new ResponseDto<>(HttpStatus.OK.value(), "신고를 기각 처리했습니다.");
    }
}
