import { Form, Input, Radio } from "antd";
import { CreditCardOutlined, MobileOutlined } from "@ant-design/icons";
import { MOBILE_MONEY, type PaymentMethod } from "./api";
import { t } from "@/i18n/t.ts";

interface Props {
    methods: PaymentMethod[];
    method: PaymentMethod | null;
    onMethod: (m: PaymentMethod) => void;
    phone: string;
    onPhone: (p: string) => void;
    methodError?: string;
    phoneError?: string;
}

/** Payment method as large choices, and the Mobile Money number when the method needs one. No card data here. */
export function PaymentMethodField({ methods, method, onMethod, phone, onPhone, methodError, phoneError }: Props) {
    return (
        <>
            <Form.Item label={t("pay.method")} validateStatus={methodError ? "error" : ""} help={methodError}>
                <Radio.Group className="fms-method-group" value={method} onChange={(e) => onMethod(e.target.value as PaymentMethod)}>
                    {methods.map((m) => (
                        <Radio.Button key={m} value={m} className={`fms-method fms-method-${m.toLowerCase()}`}>
                            <span className="fms-method-icon">{m === "CARD" ? <CreditCardOutlined /> : <MobileOutlined />}</span>
                            <span className="fms-method-text">
                <strong>{t(`pay.method.${m}`)}</strong>
                <small>{t(`pay.method.${m}.help`)}</small>
              </span>
                        </Radio.Button>
                    ))}
                </Radio.Group>
            </Form.Item>
            {method && MOBILE_MONEY.includes(method) && (
                <Form.Item label={t("pay.phone")} validateStatus={phoneError ? "error" : ""} help={phoneError ?? t("pay.phone.help")}>
                    <Input size="large" type="tel" inputMode="tel" autoComplete="tel" value={phone}
                           placeholder={t("auth.signup.phone.prompt")} onChange={(e) => onPhone(e.target.value)} />
                </Form.Item>
            )}
        </>
    );
}
