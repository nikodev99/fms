package org.gu.fms.server.account.api;

import jakarta.servlet.http.HttpServletRequest;
import org.gu.fms.server.account.ProfileService;
import org.gu.fms.server.platform.security.ClientInfo;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** The signed-in user's own profile, devices and activity. */
@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final ProfileService profile;

    public ProfileController(ProfileService profile) {
        this.profile = profile;
    }

    @GetMapping
    public TeamViews.ProfileView get() {
        return profile.profile();
    }

    @PutMapping
    public TeamViews.ProfileView update(@RequestBody TeamViews.ProfileRequest request, HttpServletRequest http) {
        return profile.update(request.fullName(), request.phone(), ClientInfo.of(http));
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(@RequestBody TeamViews.PasswordChangeRequest request, HttpServletRequest http) {
        profile.changePassword(request.currentPassword(), request.newPassword(), ClientInfo.of(http));
    }

    @PostMapping("/email")
    public TeamViews.ProfileView email(@RequestBody TeamViews.EmailChangeRequest request, HttpServletRequest http) {
        return profile.requestEmailChange(request.email(), request.password(), ClientInfo.of(http));
    }

    @PostMapping("/email/cancel")
    public TeamViews.ProfileView cancelEmail() {
        return profile.cancelEmailChange();
    }

    @GetMapping("/sessions")
    public List<TeamViews.SessionView> sessions() {
        return profile.devices();
    }

    @PostMapping("/sessions/{id}/sign-out")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void signOut(@PathVariable String id, HttpServletRequest http) {
        profile.signOut(id, ClientInfo.of(http));
    }

    @PostMapping("/sessions/sign-out-others")
    public Map<String, Integer> signOutOthers(HttpServletRequest http) {
        return Map.of("signedOut", profile.signOutOthers(ClientInfo.of(http)));
    }

    @GetMapping("/activity")
    public List<TeamViews.ActivityView> activity() {
        return profile.activity();
    }
}
