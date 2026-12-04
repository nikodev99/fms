import axios, { AxiosError, AxiosHeaders, type AxiosRequestConfig, type InternalAxiosRequestConfig } from "axios";
import { accessTokenStale, clearSession, currentAccessToken, refreshSession } from "./session";

/** One field error as returned by the API: the domain's message key and its arguments (see ApiProblemHandler). */
export interface ApiFieldError {
    field: string;
    messageKey: string;
    args: unknown[];
}

/** RFC 9457 problem body. `code` is the stable value clients branch on. */
export interface Problem {
    type?: string;
    title?: string;
    status?: number;
    detail?: string;
    code?: string;
    errors?: ApiFieldError[];
    [extra: string]: unknown;
}

export class ApiError extends Error {
    readonly status: number;
    readonly problem: Problem;

    constructor(status: number, problem: Problem) {
        super(problem.detail ?? problem.title ?? `HTTP ${status}`);
        this.status = status;
        this.problem = problem;
    }

    get code(): string | undefined {
        return this.problem.code;
    }

    get fieldErrors(): ApiFieldError[] {
        return this.problem.errors ?? [];
    }
}

/** Network failure (server down, proxy error): no HTTP answer at all. */
export class NetworkError extends Error {}

/** Sign-in endpoints: no access token, and a 401 there is an answer (wrong password), not an expired session. */
const isAuthPath = (url: string | undefined) => (url ?? "").startsWith("/api/auth/");

/** Marks a request already replayed after a refresh, so a second 401 ends the session instead of looping. */
interface RetriableConfig extends InternalAxiosRequestConfig {
    _retried?: boolean;
}

/**
 * The application's HTTP client. Same origin (the Vite proxy in dev, the reverse proxy in production), JSON both
 * ways. The refresh cookie is never handled here: session.ts uses its own bare axios calls for /api/auth/refresh
 * and /logout, so a refused refresh cannot loop through these interceptors.
 */
export const http = axios.create({
    headers: { Accept: "application/json", "Content-Type": "application/json" },
    withCredentials: true,
});

/** Access token from memory, refreshed first when it is about to expire. */
http.interceptors.request.use(async (config) => {
    if (!isAuthPath(config.url)) {
        if (accessTokenStale()) {
            await refreshSession();
        }
        const token = currentAccessToken();
        if (token) {
            config.headers.set("Authorization", `Bearer ${token}`);
        }
    }
    return config;
});

/**
 * After a 401 outside /api/auth: one refresh, one replay. If the session is really over, clear it (route guards then
 * send the user to the sign-in page). Every failure leaves as ApiError (HTTP answer) or NetworkError (none).
 */
http.interceptors.response.use(undefined, async (error: unknown) => {
    if (!(error instanceof AxiosError)) {
        throw error;
    }
    const config = error.config as RetriableConfig | undefined;
    const status = error.response?.status;
    if (status === 401 && config && !isAuthPath(config.url) && !config._retried) {
        config._retried = true;
        if (await refreshSession()) {
            config.headers = AxiosHeaders.from(config.headers);
            config.headers.delete("Authorization"); // the request interceptor sets the new token
            return http.request(config);
        }
        clearSession();
    } else if (status === 401 && config && !isAuthPath(config.url)) {
        clearSession();
    }
    if (!error.response) {
        throw new NetworkError("Network error", { cause: error });
    }
    const data: unknown = error.response.data;
    const problem: Problem = data && typeof data === "object" ? (data as Problem) : { status: error.response.status };
    if (status === 502 || status === 504) {
        throw new NetworkError(problem.detail ?? "Bad gateway", { cause: error });
    }
    throw new ApiError(error.response.status, problem);
});

/** Body of the answer; undefined for 202/204 without content. */
export async function api<T>(url: string, config: AxiosRequestConfig = {}): Promise<T> {
    const response = await http.request<T>({ url, ...config });
    return (response.data === "" ? undefined : response.data) as T;
}

export const post = <T>(url: string, body?: unknown) => api<T>(url, { method: "POST", data: body });

export const put = <T>(url: string, body: unknown) => api<T>(url, { method: "PUT", data: body });
