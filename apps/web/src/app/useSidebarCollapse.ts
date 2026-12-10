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
 * menu temporarily, over the page (the page keeps its width), and it folds back after a choice, a tap beside it or
 * a change of width.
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

    /** Folds the menu opened over the page on a narrow window (after a choice in it, or a tap beside it). */
    const close = () => setExpandedWhileNarrow(false);

    return { collapsed, narrow, toggle, close, onBreakpoint };
}
