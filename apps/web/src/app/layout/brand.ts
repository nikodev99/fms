/**
 * The FMS logo files, the same as the desktop's (BrandAssets): public/images/fms-logo-<size>.png for 16, 24, 32, 48,
 * 64, 128 and 256 px, and/or public/images/fms-logo.png (one large image).
 */
const BASE = `${import.meta.env.BASE_URL}images/`;

/** Widths offered to the browser for on-screen marks (16 and 24 are for the browser tab only). */
export const LOGO_WIDTHS = [32, 48, 64, 128, 256] as const;

export function logoFile(size: number): string {
    return `${BASE}fms-logo-${size}.png`;
}

export const LOGO_GENERIC = `${BASE}fms-logo.png`;

/**
 * srcSet with width descriptors: with `sizes`, the browser takes the smallest file at least as wide as the displayed
 * size × pixel density (34 px on a 2× phone screen → the 128 px file; on a 1× screen → the 48 px file).
 */
export function logoSrcSet(widths: readonly number[] = LOGO_WIDTHS): string {
    return widths.map((w) => `${logoFile(w)} ${w}w`).join(", ");
}
