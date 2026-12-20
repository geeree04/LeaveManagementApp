package com.geeree.leave.error;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Turns refusals into one JSON shape (RFC 9457 problem details) that the frontend can show:
 * { "status": 400, "detail": "message", "errors": { "field": "message" } }
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ApiException.class)
    ProblemDetail handle(ApiException ex) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
        if (!ex.getFieldErrors().isEmpty()) {
            p.setProperty("errors", ex.getFieldErrors());
        }
        return p;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handle(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(e -> errors.putIfAbsent(e.getField(), e.getDefaultMessage()));
        return handle(ApiException.invalid(errors));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail handle(HttpMessageNotReadableException ex) {
        return handle(new ApiException(HttpStatus.BAD_REQUEST, "The request could not be read. Check the dates and leave type."));
    }

    /** A value in the URL has the wrong type, e.g. a letter as the id or an unknown status. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail handle(MethodArgumentTypeMismatchException ex) {
        return handle(new ApiException(HttpStatus.BAD_REQUEST, "The value of '" + ex.getName() + "' is not valid."));
    }

    /** Two people changed the same request at once; the second one loses (first action wins). */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail handle(ObjectOptimisticLockingFailureException ex) {
        return handle(ApiException.conflict("This request was changed by someone else. Refresh to see its current status."));
    }
}
