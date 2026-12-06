package org.gu.fms.server.account;

import org.gu.fms.server.account.api.AccountViews;

/**
 * What a sign-in step produced: the JSON body, plus the session whose refresh token the controller puts in the
 * HttpOnly cookie ({@code null} when a code is still required).
 */
public record SignIn(AccountViews.SignInView view, Sessions.IssuedSession session) {
}
