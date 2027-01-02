package com.example.my_blog.controller.api;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.dto.BoardLikeResponseDto;
import com.example.my_blog.dto.BoardSaveRequestDto;
import com.example.my_blog.dto.ReplySaveRequestDto;
import com.example.my_blog.dto.ResponseDto;
import com.example.my_blog.service.BoardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class BoardApiController {

    private final BoardService boardService;

    @PostMapping("/api/board")
    public ResponseDto<Integer> save(
            @RequestBody BoardSaveRequestDto request,
            @AuthenticationPrincipal PrincipalDetail principal) {
        boardService.createBoard(request, principal.getUser());
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @DeleteMapping("/api/board/{id}")
    public ResponseDto<Integer> deleteById(
            @PathVariable int id,
            @AuthenticationPrincipal PrincipalDetail principal) {
        boardService.deleteBoard(id, principal.getUser().getId());
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @PutMapping("/api/board/{id}")
    public ResponseDto<Integer> update(
            @PathVariable int id,
            @RequestBody BoardSaveRequestDto request,
            @AuthenticationPrincipal PrincipalDetail principal) {
        boardService.updateBoard(id, request, principal.getUser().getId());
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @PostMapping("/api/board/{boardId}/reply")
    public ResponseDto<Integer> replySave(
            @PathVariable int boardId,
            @RequestBody ReplySaveRequestDto replySaveRequestDto,
            @AuthenticationPrincipal PrincipalDetail principal) {
        // 클라이언트 hidden 값 위변조 방지를 위해 서버 세션의 userId와 경로의 boardId를 강제 주입
        replySaveRequestDto.setUserId(principal.getUser().getId());
        replySaveRequestDto.setBoardId(boardId);

        boardService.createReply(replySaveRequestDto, principal.getUser().getDisplayName());
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @PostMapping("/api/board/{boardId}/like")
    public ResponseDto<BoardLikeResponseDto> toggleLike(
            @PathVariable int boardId,
            @AuthenticationPrincipal PrincipalDetail principal) {
        BoardLikeResponseDto result = boardService.toggleLike(boardId, principal.getUser());
        return new ResponseDto<>(HttpStatus.OK.value(), result);
    }

    @DeleteMapping("/api/board/{boardId}/reply/{replyId}")
    public ResponseDto<Integer> replyDelete(
            @PathVariable int replyId,
            @AuthenticationPrincipal PrincipalDetail principal) {
        boardService.deleteReply(replyId, principal.getUser().getId());
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }
}
