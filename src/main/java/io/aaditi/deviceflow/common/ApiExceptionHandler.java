package io.aaditi.deviceflow.common;

import io.aaditi.deviceflow.inventory.InsufficientInventoryException;
import io.aaditi.deviceflow.common.ResourceNotFoundException;
import io.aaditi.deviceflow.orders.OrderConflictException;
import io.aaditi.deviceflow.procurement.PurchaseOrderConflictException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(ResourceNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, Object> notFound(ResourceNotFoundException ex) {
        return body(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler({InsufficientInventoryException.class,
            PurchaseOrderConflictException.class, OrderConflictException.class})
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, Object> conflict(RuntimeException ex) {
        return body(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, Object> constraintConflict() {
        return body(HttpStatus.CONFLICT,
                "The request conflicts with an existing record or database constraint.");
    }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, Object> badRequest(Exception ex) {
        String message = ex instanceof IllegalArgumentException
                ? ex.getMessage() : "The request contains invalid or malformed input.";
        return body(HttpStatus.BAD_REQUEST, message);
    }

    private Map<String, Object> body(HttpStatus status, String message) {
        return Map.of("timestamp", Instant.now(), "status", status.value(),
                "error", status.getReasonPhrase(),
                "message", message == null ? "Request failed" : message);
    }
}
