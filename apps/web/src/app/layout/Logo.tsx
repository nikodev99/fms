/**
 * Placeholder mark until the chosen FMS logo (circular variant) is exported: drop it in public/logo.svg and
 * replace the <svg> below with <img src="/logo.svg" alt="FMS" />.
 */
export function Logo({ collapsed }: { collapsed: boolean }) {
    return (
        <div className="fms-logo">
            <img src={"images/fms-logo-128.png"} alt={"AFM"} />
            {!collapsed && (
                <div className="fms-logo-text">
                    <strong>FMS</strong>
                    <span>Gestion de flotte</span>
                </div>
            )}
        </div>
    );
}
