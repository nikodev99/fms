import { post } from "@/lib/api.ts";
import type { CodeChallenge, Me, SignInView } from "@/lib/session.ts";

export interface SignUpRequest {
    organisationName: string;
    fullName: string;
    email: string;
    phone: string;
    password: string;
}

export const authApi = {
    signUp: (request: SignUpRequest) => post<{ email: string }>("/api/auth/signup", request),
    resendSignup: (email: string) => post<void>("/api/auth/signup/resend", { email }),
    verifySignup: (token: string) => post<SignInView>("/api/auth/signup/verify", { token }),
    login: (email: string, password: string) => post<SignInView>("/api/auth/login", { email, password }),
    verifyCode: (challengeId: string, code: string) => post<SignInView>("/api/auth/login/code", { challengeId, code }),
    resendCode: (challengeId: string) => post<CodeChallenge>("/api/auth/login/code/resend", { challengeId }),
    forgotPassword: (email: string) => post<void>("/api/auth/password/forgot", { email }),
    resetPassword: (token: string, password: string) => post<void>("/api/auth/password/reset", { token, password }),
};

export const meApi = {
    startTwoFactor: (password: string) => post<CodeChallenge>("/api/me/two-factor/enable", { password }),
    resendTwoFactor: (challengeId: string) => post<CodeChallenge>("/api/me/two-factor/enable/resend", { challengeId }),
    confirmTwoFactor: (challengeId: string, code: string) => post<Me>("/api/me/two-factor/confirm", { challengeId, code }),
    disableTwoFactor: (password: string) => post<Me>("/api/me/two-factor/disable", { password }),
};

/**
 * The verification link is single-use: React StrictMode (dev) runs effects twice, so the call is shared per token.
 */
const verifications = new Map<string, Promise<SignInView>>();
export function verifySignupOnce(token: string): Promise<SignInView> {
    let pending = verifications.get(token);
    if (!pending) {
        pending = authApi.verifySignup(token);
        verifications.set(token, pending);
    }
    return pending;
}
