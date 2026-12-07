import type { ReactNode } from "react";
import { Form } from "antd";
import { Controller, type Control, type ControllerRenderProps, type FieldPath, type FieldValues } from "react-hook-form";

interface FieldProps<T extends FieldValues, N extends FieldPath<T>> {
    control: Control<T>;
    name: N;
    label?: ReactNode;
    help?: ReactNode;
    required?: boolean;
    /** Extra content after the label (e.g. a plan lock). */
    extra?: ReactNode;
    children: (field: ControllerRenderProps<T, N>) => ReactNode;
}

/**
 * One form field: React Hook Form controller + antd layout. The error (client check or server field error put there
 * by applyServerErrors) replaces the help text.
 */
export function Field<T extends FieldValues, N extends FieldPath<T>>(
    {control, name, label, help, required, extra, children,}: FieldProps<T, N>
) {
    return (
        <Controller
            name={name}
            control={control}
            render={({ field, fieldState }) => (
                <Form.Item
                    label={label === undefined ? undefined : extra ? <span className="fms-field-label">{label}{extra}</span> : label}
                    required={required}
                    validateStatus={fieldState.error ? "error" : undefined}
                    help={fieldState.error?.message ?? help}
                    htmlFor={name}
                >
                    {children({ ...field, ref: field.ref })}
                </Form.Item>
            )}
        />
    );
}
