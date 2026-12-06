import { useState } from "react";

const STORAGE_KEY = "fms.sidebar.collapsed";

function readStored(): boolean {
    try {
        return localStorage.getItem(STORAGE_KEY) === "true";
    } catch {
        return false;
    }
}

/**
 * Same behaviour as the desktop sidebar: collapses to icons automatically when the window is narrow, with a
 * manual toggle. On a wide window the manual choice is remembered; on a narrow one the toggle only opens the
 * menu temporarily, and it folds back when the width changes again.
 */
export function useSidebarCollapse() {
    const [manualCollapsed, setManualCollapsed] = useState(readStored);
    const [narrow, setNarrow] = useState(false);
    const [expandedWhileNarrow, setExpandedWhileNarrow] = useState(false);

    const collapsed = narrow ? !expandedWhileNarrow : manualCollapsed;

    const toggle = () => {
        if (narrow) {
            setExpandedWhileNarrow((v) => !v);
            return;
        }
        const next = !manualCollapsed;
        setManualCollapsed(next);
        try {
            localStorage.setItem(STORAGE_KEY, String(next));
        } catch {
            // storage unavailable
        }
    };

    const onBreakpoint = (broken: boolean) => {
        setNarrow(broken);
        setExpandedWhileNarrow(false);
    };

    return { collapsed, toggle, onBreakpoint };
}
