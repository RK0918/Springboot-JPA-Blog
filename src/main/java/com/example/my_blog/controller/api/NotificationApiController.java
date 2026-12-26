package com.example.my_blog.controller.api;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.dto.NotificationDto;
import com.example.my_blog.dto.ResponseDto;
import com.example.my_blog.service.BoardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class NotificationApiController {

    private final BoardService boardService;

    @GetMapping("/api/notifications")
    public ResponseDto<List<NotificationDto>> listUnread(@AuthenticationPrincipal PrincipalDetail principal) {
        List<NotificationDto> items = boardService.getUnreadNotifications(principal.getUser().getId());
        return new ResponseDto<>(HttpStatus.OK.value(), items);
    }

    @PostMapping("/api/notifications/{id}/read")
    public ResponseDto<Integer> markRead(
            @PathVariable int id,
            @AuthenticationPrincipal PrincipalDetail principal) {
        boardService.markNotificationRead(id, principal.getUser().getId());
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @PostMapping("/api/notifications/read-all")
    public ResponseDto<Integer> markAllRead(@AuthenticationPrincipal PrincipalDetail principal) {
        boardService.markAllNotificationsRead(principal.getUser().getId());
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }
}
