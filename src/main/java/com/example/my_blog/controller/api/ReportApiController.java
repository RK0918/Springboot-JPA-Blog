package com.example.my_blog.controller.api;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.dto.ReportCreateRequestDto;
import com.example.my_blog.dto.ResponseDto;
import com.example.my_blog.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ReportApiController {

    private final ReportService reportService;

    @PostMapping("/api/reports")
    public ResponseDto<String> createReport(
            @RequestBody ReportCreateRequestDto dto,
            @AuthenticationPrincipal PrincipalDetail principal) {
        reportService.createReport(principal.getUser().getId(), dto);
        return new ResponseDto<>(HttpStatus.OK.value(), "신고가 접수되었습니다.");
    }
}
