package com.example.my_blog.controller.api;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.dto.MessageDto;
import com.example.my_blog.dto.MessageSendRequestDto;
import com.example.my_blog.dto.MessageThreadDto;
import com.example.my_blog.dto.ResponseDto;
import com.example.my_blog.service.MessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 유저 간 구름메시지(DM) REST API.
 * 향후 Next.js 프론트엔드 전환 시에도 동일 경로·DTO 계약을 그대로 재사용한다.
 */
@RestController
@RequestMapping("/api/messages")
@RequiredArgsConstructor
public class MessageApiController {

    private static final int DEFAULT_PAGE_SIZE = 15;
    private static final int MAX_PAGE_SIZE = 50;

    private final MessageService messageService;

    @GetMapping("/threads")
    public ResponseDto<Map<String, Object>> threads(@AuthenticationPrincipal PrincipalDetail principal) {
        int userId = principal.getUser().getId();
        List<MessageThreadDto> threads = messageService.getThreads(userId);
        return new ResponseDto<>(HttpStatus.OK.value(), Map.of(
                "threads", threads,
                "unreadCount", messageService.getUnreadCount(userId)
        ));
    }

    @GetMapping("/thread/{peerId}")
    public ResponseDto<Map<String, Object>> threadDetail(
            @PathVariable int peerId,
            @RequestParam(defaultValue = "0") int afterId,
            @AuthenticationPrincipal PrincipalDetail principal) {
        return new ResponseDto<>(
                HttpStatus.OK.value(),
                messageService.getThreadDetail(principal.getUser().getId(), peerId, afterId)
        );
    }

    @PostMapping("/thread/{peerId}")
    public ResponseDto<MessageDto> sendToPeer(
            @PathVariable int peerId,
            @RequestBody MessageSendRequestDto dto,
            @AuthenticationPrincipal PrincipalDetail principal) {
        MessageDto created = messageService.sendToPeer(
                principal.getUser().getId(),
                peerId,
                dto != null ? dto.getContent() : null
        );
        return new ResponseDto<>(HttpStatus.OK.value(), created);
    }

    @GetMapping("/received")
    public ResponseDto<Map<String, Object>> received(
            @AuthenticationPrincipal PrincipalDetail principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        int userId = principal.getUser().getId();
        Page<MessageDto> result = messageService.getReceived(userId, PageRequest.of(Math.max(0, page), clampSize(size)));
        return new ResponseDto<>(HttpStatus.OK.value(), Map.of(
                "items", result.getContent(),
                "page", result.getNumber(),
                "totalPages", result.getTotalPages(),
                "totalElements", result.getTotalElements(),
                "unreadCount", messageService.getUnreadCount(userId)
        ));
    }

    @GetMapping("/sent")
    public ResponseDto<Map<String, Object>> sent(
            @AuthenticationPrincipal PrincipalDetail principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        int userId = principal.getUser().getId();
        Page<MessageDto> result = messageService.getSent(userId, PageRequest.of(Math.max(0, page), clampSize(size)));
        return new ResponseDto<>(HttpStatus.OK.value(), Map.of(
                "items", result.getContent(),
                "page", result.getNumber(),
                "totalPages", result.getTotalPages(),
                "totalElements", result.getTotalElements()
        ));
    }

    @GetMapping("/unread-count")
    public ResponseDto<Long> unreadCount(@AuthenticationPrincipal PrincipalDetail principal) {
        long count = messageService.getUnreadCount(principal.getUser().getId());
        return new ResponseDto<>(HttpStatus.OK.value(), count);
    }

    @GetMapping("/{id}")
    public ResponseDto<MessageDto> detail(
            @PathVariable int id,
            @AuthenticationPrincipal PrincipalDetail principal) {
        MessageDto dto = messageService.readMessage(id, principal.getUser().getId());
        return new ResponseDto<>(HttpStatus.OK.value(), dto);
    }

    @PostMapping
    public ResponseDto<MessageDto> send(
            @RequestBody MessageSendRequestDto dto,
            @AuthenticationPrincipal PrincipalDetail principal) {
        MessageDto created = messageService.send(
                principal.getUser().getId(),
                dto != null ? dto.getReceiverNickname() : null,
                dto != null ? dto.getContent() : null
        );
        return new ResponseDto<>(HttpStatus.OK.value(), created);
    }

    @DeleteMapping("/{id}")
    public ResponseDto<Integer> delete(
            @PathVariable int id,
            @AuthenticationPrincipal PrincipalDetail principal) {
        messageService.deleteMessage(id, principal.getUser().getId());
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    private int clampSize(int size) {
        if (size <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
