/**
 * Placeholder mark until the chosen FMS logo (circular variant) is exported: drop it in public/logo.svg and
 * replace the <svg> below with <img src="/logo.svg" alt="FMS" />.
 */
export function Logo({ collapsed }: { collapsed: boolean }) {
    return (
        <div className="fms-logo">
            <svg width="34" height="34" viewBox="0 0 34 34" aria-hidden="true">
                <circle cx="17" cy="17" r="16" fill="#1d5bb8" stroke="#ffffff" strokeOpacity="0.25" />
                <text x="17" y="21.5" textAnchor="middle" fontSize="11" fontWeight="700" fill="#ffffff" fontFamily="system-ui">
                    FMS
                </text>
            </svg>
            {!collapsed && (
                <div className="fms-logo-text">
                    <strong>FMS</strong>
                    <span>Gestion de flotte</span>
                </div>
            )}
        </div>
    );
}
