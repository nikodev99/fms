import type { FieldValues, Path, UseFormSetError } from "react-hook-form";
import { ApiError } from "./api";
import { errorMessage } from "./errors";
import { t } from "../i18n/t";

/**
 * Puts the server's refusal where the user looks: a 422 field error under its field (domain message key translated),
 * anything else (or a field this form does not have) in the returned list, shown above the form.
 */
export function applyServerErrors<T extends FieldValues>(
    error: unknown,
    setError: UseFormSetError<T>,
    fields: readonly string[],
): string[] {
    if (error instanceof ApiError && error.code === "validation_failed") {
        const global: string[] = [];
        for (const fe of error.fieldErrors) {
            const text = t(fe.messageKey, ...fe.args);
            if (fields.includes(fe.field)) {
                setError(fe.field as Path<T>, { type: "server", message: text });
            } else {
                global.push(text);
            }
        }
        return global;
    }
    return [errorMessage(error)];
}
