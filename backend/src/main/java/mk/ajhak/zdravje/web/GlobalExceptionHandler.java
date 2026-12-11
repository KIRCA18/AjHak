package mk.ajhak.zdravje.web;

import java.util.NoSuchElementException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import mk.ajhak.zdravje.api.ApiError;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.server.ResponseStatusException;

/**
 * Maps exceptions to {@code ApiError} JSON with Macedonian user messages.
 * Conventions for all controllers: {@link NoSuchElementException} → 404, {@link IllegalArgumentException} → 400,
 * {@link ResponseStatusException} → its status (its reason, if set, is used as the MK message).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ApiError> notFound(NoSuchElementException e, HttpServletResponse res) {
        return body(res, HttpStatus.NOT_FOUND, "Не е пронајдено.", e.getMessage());
    }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiError> badRequest(Exception e, HttpServletResponse res) {
        return body(res, HttpStatus.BAD_REQUEST, "Неважечко барање. Проверете ги внесените податоци.", e.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> tooLarge(MaxUploadSizeExceededException e, HttpServletResponse res) {
        return body(res, HttpStatus.CONTENT_TOO_LARGE, "Датотеката е преголема (најмногу 15 MB).", null);
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ApiError> multipart(MultipartException e, HttpServletResponse res) {
        return body(res, HttpStatus.BAD_REQUEST, "Датотеката не може да се прими. Обидете се повторно.", e.getMessage());
    }

    /** Client went away / SSE stream closed: nothing can be written. */
    @ExceptionHandler({AsyncRequestNotUsableException.class, AsyncRequestTimeoutException.class})
    public ResponseEntity<ApiError> asyncGone(Exception e) {
        log.debug("async request ended: {}", e.toString());
        return null;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> any(Exception e, HttpServletRequest req, HttpServletResponse res) {
        if (e instanceof ResponseStatusException rse) {
            String reason = rse.getReason();
            return body(res, rse.getStatusCode(), reason != null && !reason.isBlank() ? reason : messageFor(rse.getStatusCode()), null);
        }
        if (e instanceof ErrorResponse er) {
            return body(res, er.getStatusCode(), messageFor(er.getStatusCode()), e.getMessage());
        }
        log.error("Unhandled error on {} {}", req.getMethod(), req.getRequestURI(), e);
        return body(res, HttpStatus.INTERNAL_SERVER_ERROR, "Настана грешка. Ве молиме, обидете се повторно.", e.getClass().getSimpleName());
    }

    static String messageFor(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "Неважечко барање. Проверете ги внесените податоци.";
            case 401, 403 -> "Немате пристап до овој дел.";
            case 404 -> "Не е пронајдено.";
            case 405 -> "Оваа операција не е дозволена.";
            case 406, 415 -> "Форматот на барањето не е поддржан.";
            case 413 -> "Датотеката е преголема (најмногу 15 MB).";
            case 503 -> "Услугата моментално не е достапна. Обидете се повторно наскоро.";
            default -> status.is4xxClientError()
                    ? "Барањето не може да се изврши."
                    : "Настана грешка. Ве молиме, обидете се повторно.";
        };
    }

    private static ResponseEntity<ApiError> body(HttpServletResponse res, HttpStatusCode status, String msg, String detail) {
        if (res != null && res.isCommitted()) return null; // e.g. mid-SSE: nothing more can be written
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(new ApiError(msg, detail));
    }
}
