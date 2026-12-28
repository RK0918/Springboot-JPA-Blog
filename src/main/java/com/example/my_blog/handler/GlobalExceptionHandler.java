package com.example.my_blog.handler;


import com.example.my_blog.dto.ResponseDto;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@ControllerAdvice
@RestController
public class GlobalExceptionHandler {

    @ExceptionHandler(value = AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ResponseDto<String> handleAccessDeniedException(AccessDeniedException e) {
        return new ResponseDto<String>(
                HttpStatus.FORBIDDEN.value(),
                e.getMessage()
        );
    }

    @ExceptionHandler(value = Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ResponseDto<String> handleArgumentException(Exception e) {
        return new ResponseDto<String>(
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                e.getMessage()
        );

    }

    @ExceptionHandler(value = DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ResponseDto<String> handleDataIntegrityViolationException(DataIntegrityViolationException e) {
        return new ResponseDto<String>(
                HttpStatus.CONFLICT.value(),
                "이미 사용 중인 정보(아이디·이메일 등)입니다. 다시 확인해주세요."
        );
    }

    @ExceptionHandler(value = IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ResponseDto<String> handleIllegalArgumentException(IllegalArgumentException e) {
        return new ResponseDto<String>(
                HttpStatus.BAD_REQUEST.value(),
                e.getMessage()
        );
    }

}
