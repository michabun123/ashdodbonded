package com.mnjlabs.sclad.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;
import java.util.stream.Collectors;

/** RFC 7807 errors; the {@code detail} text is translated to the request's Accept-Language (he / en / ru). */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final MessageSource messages;

    public GlobalExceptionHandler(MessageSource messages) {
        this.messages = messages;
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    ProblemDetail notFound(ResourceNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ex);
    }

    @ExceptionHandler(com.mnjlabs.sclad.service.UserService.UserNotFoundException.class)
    ProblemDetail userNotFound(LocalizedException ex) {
        return problem(HttpStatus.NOT_FOUND, ex);
    }

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail entryNotFound(NotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ex);
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail conflict(ConflictException ex) {
        return problem(HttpStatus.CONFLICT, ex);
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ProblemDetail tooLarge(org.springframework.web.multipart.MaxUploadSizeExceededException ex) {
        return withCode(HttpStatus.PAYLOAD_TOO_LARGE, "error.photo.tooLarge", "8");
    }

    @ExceptionHandler({org.springframework.web.multipart.support.MissingServletRequestPartException.class,
            org.springframework.web.multipart.MultipartException.class})
    ProblemDetail missingFile(Exception ex) {
        return withCode(HttpStatus.BAD_REQUEST, "error.photo.empty");
    }

    @ExceptionHandler(LoginFailedException.class)
    ProblemDetail loginFailed(LoginFailedException ex) {
        return problem(HttpStatus.UNAUTHORIZED, ex);
    }

    @ExceptionHandler(DuplicateUserException.class)
    ProblemDetail duplicateUser(DuplicateUserException ex) {
        return problem(HttpStatus.CONFLICT, ex);
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    ProblemDetail denied(org.springframework.security.access.AccessDeniedException ex) {
        return withCode(HttpStatus.FORBIDDEN, "error.auth.forbidden");
    }

    @ExceptionHandler(ReportClosedException.class)
    ProblemDetail closed(ReportClosedException ex) {
        return problem(HttpStatus.CONFLICT, ex);
    }

    @ExceptionHandler(BusinessValidationException.class)
    ProblemDetail business(BusinessValidationException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, ex);
    }

    @ExceptionHandler(com.mnjlabs.sclad.mail.MailNotConfiguredException.class)
    public ProblemDetail mailNotConfigured(com.mnjlabs.sclad.mail.MailNotConfiguredException ex) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, ex);
    }

    @ExceptionHandler(com.mnjlabs.sclad.mail.MailSendFailedException.class)
    public ProblemDetail mailFailed(com.mnjlabs.sclad.mail.MailSendFailedException ex) {
        return problem(HttpStatus.BAD_GATEWAY, ex);
    }

    @ExceptionHandler(RecognitionFailedException.class)
    ProblemDetail recognitionFailed(RecognitionFailedException ex) {
        return problem(HttpStatus.BAD_GATEWAY, ex);
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail concurrent(ObjectOptimisticLockingFailureException ex) {
        return withCode(HttpStatus.CONFLICT, "error.report.concurrent");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalid(MethodArgumentNotValidException ex) {
        // field messages are already localized by the validator (MessageSource-backed interpolation)
        Map<String, String> errors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(f -> f.getField(), f -> String.valueOf(f.getDefaultMessage()), (a, b) -> a));
        ProblemDetail pd = withCode(HttpStatus.BAD_REQUEST, "error.validation");
        pd.setProperty("errors", errors);
        return pd;
    }

    /** Unknown address (e.g. an API path that does not exist): 404, not "unexpected error". */
    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    ProblemDetail noResource(org.springframework.web.servlet.resource.NoResourceFoundException ex) {
        return withCode(HttpStatus.NOT_FOUND, "error.notFound");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception ex) {
        log.error("Unexpected error", ex);
        return withCode(HttpStatus.INTERNAL_SERVER_ERROR, "error.unexpected");
    }

    private ProblemDetail problem(HttpStatus status, LocalizedException ex) {
        log.debug("{} -> {}: {}", ex.getCode(), status.value(), ex.getMessage());
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, text(ex.getCode(), ex.getArgs()));
        pd.setProperty("code", ex.getCode());
        return pd;
    }

    private ProblemDetail withCode(HttpStatus status, String code, Object... args) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, text(code, args));
        pd.setProperty("code", code);
        return pd;
    }

    private String text(String code, Object... args) {
        return messages.getMessage(code, args, code, LocaleContextHolder.getLocale());
    }
}
