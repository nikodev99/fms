import { describe, expect, it } from "vitest";
import { LOGO_GENERIC, logoFile, logoSrcSet } from "./brand.ts";

describe("logo files", () => {
    it("uses the desktop file names under public/images", () => {
        expect(logoFile(64)).toBe("/images/fms-logo-64.png");
        expect(LOGO_GENERIC).toBe("/images/fms-logo.png");
    });

    it("offers every on-screen width with its descriptor, smallest first", () => {
        expect(logoSrcSet()).toBe(
            "/images/fms-logo-32.png 32w, /images/fms-logo-48.png 48w, /images/fms-logo-64.png 64w, " +
            "/images/fms-logo-128.png 128w, /images/fms-logo-256.png 256w",
        );
    });
});
