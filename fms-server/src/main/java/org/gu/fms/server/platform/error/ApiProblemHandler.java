package org.gu.fms.server.platform.error;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.server.account.AuthException;
import org.gu.fms.server.billing.BillingUnavailableException;
import org.gu.fms.server.platform.security.PasswordHasher;
import org.gu.fms.server.tenant.NoTenantException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * RFC 9457 responses with a stable {@code code} the web and mobile apps branch on.
 * Validation errors carry the DOMAIN message keys and arguments (FieldError): each client translates them,
 * exactly like the desktop does with messages.properties.
 * <pre>
 * validation_failed        422  errors: [{field, messageKey, args}]
 * stale_data               409  reload the record (also a concurrent save detected at commit)
 * endpoint_not_found       404  no endpoint for the method and path (server older than the web application)
 * not_found                404
 * authentication_required  401  no or expired access token (the web then tries the refresh cookie once)
 * access_denied            403  the role does not allow it (e.g. subscription choice: owner only)
 * malformed_request        400
 * server_busy              503  too many password checks at once (Retry-After)
 * payment_unavailable      503  no payment gateway configured
 * Sign-in refusals (AuthException): invalid_credentials 401, email_not_verified 403, account_disabled 403,
 * account_locked 423 (retryAfterSeconds), code_invalid 400 (attemptsLeft), code_expired 410, too_soon 429
 * (retryAfterSeconds), too_many_codes 429, token_invalid 400, token_expired 410, session_invalid 401,
 * refresh_race 401, client_header_required 403.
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

    /** Two saves of the same row at the same moment: the second fails on the @Version column at commit. */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail staleAtCommit(ObjectOptimisticLockingFailureException e) {
        return problem(HttpStatus.CONFLICT, "stale_data", "Modified by someone else",
                "The record was modified by someone else");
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

    /**
     * No endpoint for this method and path (Spring's default answer has no {@code code}, the web could only show
     * "HTTP 404"). Usually a web application newer than the server it talks to.
     */
    @ExceptionHandler(NoResourceFoundException.class)
    ProblemDetail noEndpoint(NoResourceFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "endpoint_not_found", "No such endpoint",
                "No endpoint for " + e.getHttpMethod() + " /" + e.getResourcePath());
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
