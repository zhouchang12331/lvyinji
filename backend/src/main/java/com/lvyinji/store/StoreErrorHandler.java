package com.lvyinji.store;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class StoreErrorHandler {
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail constraintViolation() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "数据已存在或仍有关联记录，请检查后重试");
    }
}

