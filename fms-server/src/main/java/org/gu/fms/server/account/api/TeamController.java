package org.gu.fms.server.account.api;

import jakarta.servlet.http.HttpServletRequest;
import org.gu.fms.server.account.TeamService;
import org.gu.fms.server.platform.security.ClientInfo;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Team members — owner only (403 otherwise). No DELETE: a member is disabled, an invitation cancelled. */
@RestController
@RequestMapping("/api/team")
public class TeamController {

    private final TeamService team;

    public TeamController(TeamService team) {
        this.team = team;
    }

    @GetMapping
    public TeamViews.TeamView team() {
        return team.team();
    }

    @GetMapping("/activity")
    public List<TeamViews.ActivityView> activity(@RequestParam(required = false) Long userId) {
        return team.activity(userId);
    }

    @PostMapping("/invitations")
    public TeamViews.InvitationView invite(@RequestBody TeamViews.InviteRequest request, HttpServletRequest http) {
        return team.invite(request.email(), request.role(), ClientInfo.of(http));
    }

    @PostMapping("/invitations/{id}/resend")
    public TeamViews.InvitationView resend(@PathVariable long id, HttpServletRequest http) {
        return team.resend(id, ClientInfo.of(http));
    }

    @PostMapping("/invitations/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable long id, HttpServletRequest http) {
        team.cancel(id, ClientInfo.of(http));
    }

    @PutMapping("/members/{userId}/role")
    public TeamViews.MemberView role(@PathVariable long userId, @RequestBody TeamViews.RoleRequest request,
                                     HttpServletRequest http) {
        return team.changeRole(userId, request.role(), ClientInfo.of(http));
    }

    @PostMapping("/members/{userId}/disable")
    public TeamViews.MemberView disable(@PathVariable long userId, HttpServletRequest http) {
        return team.setActive(userId, false, ClientInfo.of(http));
    }

    @PostMapping("/members/{userId}/enable")
    public TeamViews.MemberView enable(@PathVariable long userId, HttpServletRequest http) {
        return team.setActive(userId, true, ClientInfo.of(http));
    }
}
