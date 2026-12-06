import { useState } from "react";
import { LOGO_GENERIC, logoFile, logoSrcSet } from "./brand.ts";

type MarkProps = {
    /** Displayed size in CSS pixels (width = height). */
    size: number;
    /**
     * Displayed size per screen width when CSS changes it, as an HTML `sizes` value, e.g.
     * "(max-width: 860px) 34px, 44px". Defaults to `size`.
     */
    sizes?: string;
    /** Empty when the name "FMS" is written next to the mark. */
    alt?: string;
};

/**
 * The FMS mark. The browser picks the file matching the displayed size and the screen's pixel density. Same fallback
 * order as the desktop: the sized files, then fms-logo.png, then the drawn "FMS" monogram if no file is found.
 */
export function LogoMark({ size, sizes, alt = "" }: MarkProps) {
    const [step, setStep] = useState<"sized" | "generic" | "monogram">("sized");
    if (step === "monogram") {
        return <Monogram size={size} label={alt} />;
    }
    const sized = step === "sized";
    return (
        <img
            key={step}
            className="fms-logo-mark"
            src={sized ? logoFile(64) : LOGO_GENERIC}
            srcSet={sized ? logoSrcSet() : undefined}
            sizes={sized ? (sizes ?? `${size}px`) : undefined}
            width={size}
            height={size}
            alt={alt}
            decoding="async"
            onError={() => setStep(sized ? "generic" : "monogram")}
        />
    );
}

/** Sidebar and sign-in panel: the mark, with the name beside it unless the sidebar is collapsed. */
export function Logo({ collapsed, size = 34, sizes }: { collapsed: boolean; size?: number; sizes?: string }) {
    return (
        <div className="fms-logo">
            <LogoMark size={size} sizes={sizes} alt={collapsed ? "FMS" : ""} />
            {!collapsed && (
                <div className="fms-logo-text">
                    <strong>FMS</strong>
                    <span>Gestion de flotte</span>
                </div>
            )}
        </div>
    );
}

function Monogram({ size, label }: { size: number; label: string }) {
    return (
        <svg className="fms-logo-mark" width={size} height={size} viewBox="0 0 34 34"
             role={label ? "img" : undefined} aria-label={label || undefined} aria-hidden={label ? undefined : true}>
            <circle cx="17" cy="17" r="16" fill="#1d5bb8" stroke="#ffffff" strokeOpacity="0.25" />
            <text x="17" y="21.5" textAnchor="middle" fontSize="11" fontWeight="700" fill="#ffffff" fontFamily="system-ui">
                FMS
            </text>
        </svg>
    );
}
