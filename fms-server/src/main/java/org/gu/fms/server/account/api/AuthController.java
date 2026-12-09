package org.gu.fms.server.account.api;

import jakarta.servlet.http.HttpServletRequest;
import org.gu.fms.server.account.*;
import org.gu.fms.server.account.api.AccountRequests.*;
import org.gu.fms.server.account.api.AccountViews.*;
import org.gu.fms.server.platform.error.ApiProblemHandler;
import org.gu.fms.server.platform.security.ClientInfo;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Public sign-in endpoints (no access token). Errors: see AuthException and ApiProblemHandler.
 * <pre>
 * POST signup                 202 {email}          sign-up stored, link e-mailed (same answer for a known address)
 * POST signup/resend          202                  new link if a sign-up is waiting
 * POST signup/verify          200 SignInView       organisation + owner created, signed in (cookie set)
 * POST login                  200 SignInView       AUTHENTICATED (cookie set) or CODE_REQUIRED
 * POST login/code             200 SignInView       second step
 * POST login/code/resend      200 challenge
 * POST refresh                200 SignInView       rotates the cookie
 * POST logout                 204                  closes this device's session
 * POST activity               204                  the user is working (at most once a minute; inactivity sign-out)
 * POST password/forgot        202
 * POST password/reset         204                  every session closed
 * GET  invitation?token=      200 InvitationLookup what the invitation page shows
 * POST invitation/accept      200 SignInView       account + membership created, signed in (cookie set)
 * POST email/confirm          204                  new address of the profile confirmed by its link
 * </pre>
 * Rate limiting per IP address belongs to the reverse proxy in front of the API (see the README).
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    /** Required on the two cookie endpoints: a cross-site form cannot set it, a cross-site script needs CORS. */
    static final String CLIENT_HEADER = "X-Requested-With";

    private final SignupService signups;
    private final AuthService auth;
    private final PasswordResetService passwordReset;
    private final RefreshCookie cookie;
    private final InvitationService invitations;
    private final ProfileService profile;

    public AuthController(SignupService signups, AuthService auth, PasswordResetService passwordReset,
                          RefreshCookie cookie, InvitationService invitations, ProfileService profile) {
        this.signups = signups;
        this.auth = auth;
        this.passwordReset = passwordReset;
        this.cookie = cookie;
        this.invitations = invitations;
        this.profile = profile;
    }

    @GetMapping("/invitation")
    public TeamViews.InvitationLookup invitation(@RequestParam String token) {
        return invitations.lookup(token);
    }

    @PostMapping("/invitation/accept")
    public ResponseEntity<SignInView> acceptInvitation(@RequestBody TeamViews.AcceptInvitationRequest request,
                                                       HttpServletRequest http) {
        return respond(invitations.accept(request.token(), request.fullName(), request.phone(), request.password(),
                ClientInfo.of(http)));
    }

    @PostMapping("/email/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmEmail(@RequestBody TokenRequest request, HttpServletRequest http) {
        profile.confirmEmailChange(request.token(), ClientInfo.of(http));
    }

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> signUp(@RequestBody SignUpRequest request) {
        return Map.of("email", signups.signUp(request.toDomain()));
    }

    @PostMapping("/signup/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void resendSignup(@RequestBody EmailRequest request) {
        signups.resend(request.email());
    }

    @PostMapping("/signup/verify")
    public ResponseEntity<SignInView> verify(@RequestBody TokenRequest request, HttpServletRequest http) {
        return respond(signups.verify(request.token(), ClientInfo.of(http)));
    }

    @PostMapping("/login")
    public ResponseEntity<SignInView> login(@RequestBody LoginRequest request, HttpServletRequest http) {
        return respond(auth.login(request.email(), request.password(), ClientInfo.of(http)));
    }

    @PostMapping("/login/code")
    public ResponseEntity<SignInView> verifyCode(@RequestBody CodeRequest request, HttpServletRequest http) {
        return respond(auth.verifyLoginCode(request.id(), request.code(), ClientInfo.of(http)));
    }

    @PostMapping("/login/code/resend")
    public CodeChallengeView resendCode(@RequestBody ChallengeRequest request) {
        return auth.resendLoginCode(request.id());
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(@CookieValue(name = RefreshCookie.NAME, required = false) String token,
                                     @RequestHeader(name = CLIENT_HEADER, required = false) String client,
                                     HttpServletRequest http) {
        requireClientHeader(client);
        try {
            return respond(auth.refresh(token, ClientInfo.of(http)));
        } catch (AuthException e) {
            ResponseEntity.BodyBuilder refused = ResponseEntity.status(e.status());
            if (!"refresh_race".equals(e.code())) {
                refused.headers(cookie.clear());   // dead session: remove the cookie from the browser
            }
            // refresh_race: keep the cookie, the other tab already received the new one
            return refused.body(ApiProblemHandler.problem(e));
        }
    }

    /** Same protections as refresh (cookie limited to /api/auth, custom header). 401 = the session is already dead. */
    @PostMapping("/activity")
    public ResponseEntity<?> activity(@CookieValue(name = RefreshCookie.NAME, required = false) String token,
                                      @RequestHeader(name = CLIENT_HEADER, required = false) String client,
                                      HttpServletRequest http) {
        requireClientHeader(client);
        try {
            auth.recordActivity(token, ClientInfo.of(http));
            return ResponseEntity.noContent().build();
        } catch (AuthException e) {
            // dead or idle session: remove the cookie from the browser, as refresh does
            return ResponseEntity.status(e.status()).headers(cookie.clear()).body(ApiProblemHandler.problem(e));
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = RefreshCookie.NAME, required = false) String token,
                                       @RequestHeader(name = CLIENT_HEADER, required = false) String client,
                                       HttpServletRequest http) {
        requireClientHeader(client);
        auth.logout(token, ClientInfo.of(http));
        return ResponseEntity.noContent().headers(cookie.clear()).build();
    }

    @PostMapping("/password/forgot")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void forgotPassword(@RequestBody EmailRequest request, HttpServletRequest http) {
        passwordReset.requestReset(request.email(), ClientInfo.of(http));
    }

    @PostMapping("/password/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@RequestBody ResetPasswordRequest request, HttpServletRequest http) {
        passwordReset.reset(request.token(), request.password(), ClientInfo.of(http));
    }

    private ResponseEntity<SignInView> respond(SignIn result) {
        ResponseEntity.BodyBuilder ok = ResponseEntity.ok();
        if (result.session() != null) {
            ok.headers(cookie.set(result.session()));
        }
        return ok.body(result.view());
    }

    private static void requireClientHeader(String value) {
        if (value == null || value.isBlank()) {
            throw AuthException.missingClientHeader();
        }
    }
}
