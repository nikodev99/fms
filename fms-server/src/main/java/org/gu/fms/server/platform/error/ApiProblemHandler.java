package org.gu.fms.server.platform.error;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.server.account.AuthException;
import org.gu.fms.server.billing.BillingUnavailableException;
import org.gu.fms.server.platform.security.PasswordHasher;
import org.gu.fms.server.tenant.NoTenantException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * RFC 9457 responses with a stable {@code code} the web and mobile apps branch on.
 * Validation errors carry the DOMAIN message keys and arguments (FieldError): each client translates them,
 * exactly like the desktop does with messages.properties.
 * <pre>
 * validation_failed        422  errors: [{field, messageKey, args}]
 * stale_data               409  reload the record
 * not_found                404
 * authentication_required  401
 * malformed_request        400
 * </pre>
 * Subscription errors (402/403) are produced by the gu-subscription library's own handler.
 */
@RestControllerAdvice
public class ApiProblemHandler {

    @ExceptionHandler(ValidationException.class)
    ProblemDetail validation(ValidationException e) {
        ProblemDetail p = problem(HttpStatusCode.valueOf(422), "validation_failed", "Validation failed",
                "One or more fields are invalid");
        List<Map<String, Object>> errors = e.errors().stream().map(ApiProblemHandler::toMap).toList();
        p.setProperty("errors", errors);
        return p;
    }

    @ExceptionHandler(StaleDataException.class)
    ProblemDetail stale(StaleDataException e) {
        return problem(HttpStatus.CONFLICT, "stale_data", "Modified by someone else", e.getMessage());
    }

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail notFound(NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "not_found", "Not found", e.getMessage());
    }

    @ExceptionHandler(NoTenantException.class)
    ProblemDetail noTenant(NoTenantException e) {
        return problem(HttpStatus.UNAUTHORIZED, "authentication_required", "Authentication required", e.getMessage());
    }

    @ExceptionHandler(AuthException.class)
    ResponseEntity<ProblemDetail> auth(AuthException e) {
        ResponseEntity.BodyBuilder response = ResponseEntity.status(e.status());
        Object retryAfter = e.properties().get("retryAfterSeconds");
        if (retryAfter != null) {
            response.header(HttpHeaders.RETRY_AFTER, retryAfter.toString());
        }
        return response.body(problem(e));
    }

    /** Body of a sign-in refusal; also used by AuthController when it must add a header (cleared cookie). */
    public static ProblemDetail problem(AuthException e) {
        ProblemDetail p = problem(HttpStatusCode.valueOf(e.status()), e.code(), e.code().replace('_', ' '),
                e.getMessage());
        e.properties().forEach(p::setProperty);
        return p;
    }

    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail accessDenied(AccessDeniedException e) {
        return problem(HttpStatus.FORBIDDEN, "access_denied", "Access denied", "Your role does not allow this operation");
    }

    @ExceptionHandler(PasswordHasher.ServerBusyException.class)
    ResponseEntity<ProblemDetail> busy(PasswordHasher.ServerBusyException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).header(HttpHeaders.RETRY_AFTER, "5")
                .body(problem(HttpStatus.SERVICE_UNAVAILABLE, "server_busy", "Server busy", "Try again in a few seconds"));
    }

    @ExceptionHandler(BillingUnavailableException.class)
    ProblemDetail billingUnavailable(BillingUnavailableException e) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "payment_unavailable", "Payment unavailable", e.getMessage());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ProblemDetail malformed(Exception e) {
        return problem(HttpStatus.BAD_REQUEST, "malformed_request", "Malformed request",
                "The request body or a parameter has an invalid format");
    }

    private static Map<String, Object> toMap(FieldError f) {
        return Map.of(
                "field", f.field() == null ? "" : f.field(),
                "messageKey", f.messageKey(),
                "args", f.args());
    }

    private static ProblemDetail problem(HttpStatusCode status, String code, String title, String detail) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detail);
        p.setType(URI.create("urn:fms:" + code));
        p.setTitle(title);
        p.setProperty("code", code);
        return p;
    }
}
