import { describe, expect, it } from "vitest";
import { errorMessage, formatWait } from "./errors";
import { ApiError } from "./api";
import { safeRedirect } from "../features/auth/LoginPage";

describe("sign-in messages", () => {
    it("formats waits", () => {
        expect(formatWait(42)).toBe("42 s");
        expect(formatWait(61)).toBe("2 min");
        expect(formatWait(3600)).toBe("1 h 00");
    });

    it("explains a lock and a wrong code with the server's numbers", () => {
        expect(errorMessage(new ApiError(423, { code: "account_locked", retryAfterSeconds: 120 })))
            .toBe("Trop de tentatives. Réessayez dans 2 min.");
        expect(errorMessage(new ApiError(400, { code: "code_invalid", attemptsLeft: 3 })))
            .toBe("Code incorrect. Il vous reste 3 essai(s).");
        expect(errorMessage(new ApiError(401, { code: "invalid_credentials" })))
            .toBe("Adresse e-mail ou mot de passe incorrect.");
    });

    it("follows only same-site redirects after sign-in", () => {
        expect(safeRedirect("/vehicles?status=ACTIVE")).toBe("/vehicles?status=ACTIVE");
        expect(safeRedirect("//evil.example/x")).toBe("/");
        expect(safeRedirect("https://evil.example")).toBe("/");
        expect(safeRedirect(undefined)).toBe("/");
    });
});
