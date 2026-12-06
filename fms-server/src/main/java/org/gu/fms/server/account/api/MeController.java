package org.gu.fms.server.account.api;

import jakarta.servlet.http.HttpServletRequest;
import org.gu.fms.server.account.MeViews;
import org.gu.fms.server.account.TwoFactorService;
import org.gu.fms.server.platform.security.AuthenticatedUser;
import org.gu.fms.server.platform.security.ClientInfo;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The signed-in user and their own security settings.
 * <pre>
 * GET  /api/me
 * POST /api/me/two-factor/enable          {password}            → challenge (code e-mailed)
 * POST /api/me/two-factor/enable/resend   {challengeId}         → challenge
 * POST /api/me/two-factor/confirm         {challengeId, code}   → me (2FA on, other sessions closed)
 * POST /api/me/two-factor/disable         {password}            → me (2FA off, other sessions closed)
 * </pre>
 */
@RestController
@RequestMapping("/api/me")
public class MeController {

    private final MeViews meViews;
    private final TwoFactorService twoFactor;

    public MeController(MeViews meViews, TwoFactorService twoFactor) {
        this.meViews = meViews;
        this.twoFactor = twoFactor;
    }

    @GetMapping
    public AccountViews.MeView me() {
        return meViews.of(AuthenticatedUser.current().userId());
    }

    @PostMapping("/two-factor/enable")
    public AccountViews.CodeChallengeView startEnable(@RequestBody AccountRequests.PasswordRequest request, HttpServletRequest http) {
        return twoFactor.startEnable(AuthenticatedUser.current(), request.password(), ClientInfo.of(http));
    }

    @PostMapping("/two-factor/enable/resend")
    public AccountViews.CodeChallengeView resendEnable(@RequestBody AccountRequests.ChallengeRequest request) {
        return twoFactor.resendEnableCode(AuthenticatedUser.current(), request.id());
    }

    @PostMapping("/two-factor/confirm")
    public AccountViews.MeView confirm(@RequestBody AccountRequests.CodeRequest request, HttpServletRequest http) {
        return twoFactor.confirmEnable(AuthenticatedUser.current(), request.id(), request.code(), ClientInfo.of(http));
    }

    @PostMapping("/two-factor/disable")
    public AccountViews.MeView disable(@RequestBody AccountRequests.PasswordRequest request, HttpServletRequest http) {
        return twoFactor.disable(AuthenticatedUser.current(), request.password(), ClientInfo.of(http));
    }
}
