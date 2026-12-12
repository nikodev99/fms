import { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Alert, App, Button, Col, Descriptions, Divider, Drawer, Form, Input, Row, Space, Table, Typography } from "antd";
import { useQueryClient } from "@tanstack/react-query";
import { CheckOutlined, CloseCircleOutlined, DollarOutlined, RollbackOutlined } from "@ant-design/icons";
import {
    fetchPayslip, useCancelPayslip, usePayPayslip, useReverseSalaryPayment, useSavePayslip, useValidatePayslip,
} from "./api";
import type { Payslip, PayslipLine } from "./types";
import { PayslipStatusTag, monthLabel } from "./PayslipStatusTag";
import { Field } from "@/components/Field";
import { MoneyInput } from "@/components/inputs";
import { PaymentModal } from "@/components/finance/PaymentModal";
import { ReasonModal } from "@/components/finance/ReasonModal";
import { useModuleAccess } from "@/components/fleet/access";
import { applyServerErrors } from "@/lib/forms";
import { errorMessage } from "@/lib/errors";
import { formatDate, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

const schema = z.object({
    adjustment: z.number().nullable(),
    adjustmentReason: z.string(),
    advanceRecovered: z.number().nullable(),
    shortageRecovered: z.number().nullable(),
    otherDebtRecovered: z.number().nullable(),
    recoveryNote: z.string(),
});
type Values = z.infer<typeof schema>;
const FIELDS = ["adjustment", "adjustmentReason", "advanceRecovered", "shortageRecovered", "otherDebtRecovered", "recoveryNote"];

function percent(bp: number): string {
    return `${(bp / 100).toLocaleString("fr-FR", { maximumFractionDigits: 2 })} %`;
}

/**
 * A payslip: its calculation (every figure from the server), the draft's adjustment and recoveries, and the actions
 * of its life (validate, record the payment made outside the application, reverse it, cancel).
 */
export function PayslipDrawer({ payslip, onClose }: { payslip: Payslip | null; onClose: () => void }) {
    const { message, modal } = App.useApp();
    const client = useQueryClient();
    const prepare = useModuleAccess("PAYROLL");
    const control = useModuleAccess("PAYROLL_CONTROL");
    const save = useSavePayslip();
    const validate = useValidatePayslip();
    const pay = usePayPayslip();
    const reversePayment = useReverseSalaryPayment();
    const cancel = useCancelPayslip();
    const [current, setCurrent] = useState<Payslip | null>(payslip);
    const [errors, setErrors] = useState<string[]>([]);
    const [paying, setPaying] = useState(false);
    const [cancelling, setCancelling] = useState(false);
    const [reversing, setReversing] = useState(false);
    const form = useForm<Values>({ resolver: zodResolver(schema) });

    useEffect(() => {
        setCurrent(payslip);
        setErrors([]);
    }, [payslip]);

    useEffect(() => {
        if (current) {
            form.reset({
                adjustment: current.adjustment,
                adjustmentReason: current.adjustmentReason ?? "",
                advanceRecovered: current.advanceRecovered,
                shortageRecovered: current.shortageRecovered,
                otherDebtRecovered: current.otherDebtRecovered,
                recoveryNote: current.recoveryNote ?? "",
            });
        }
    }, [current]);

    if (!current) {
        return <Drawer open={false} />;
    }
    const p = current;
    const money = (v: number) => formatMoney(v, p.currency);
    const draft = p.status === "DRAFT";
    /** An employee (not a driver): no driver account, so no recovery. */
    const employee = p.employeeId !== null;
    const editable = draft && prepare.editable;

    const submit = form.handleSubmit(async (v) => {
        setErrors([]);
        const text = (s: string) => (s.trim() === "" ? null : s.trim());
        try {
            const saved = await save.mutateAsync({ id: p.id, request: {
                    version: p.version,
                    adjustment: v.adjustment,
                    adjustmentReason: text(v.adjustmentReason),
                    advanceRecovered: v.advanceRecovered,
                    shortageRecovered: v.shortageRecovered,
                    otherDebtRecovered: v.otherDebtRecovered,
                    recoveryNote: text(v.recoveryNote),
                } });
            setCurrent(saved);
            void message.success(t("payroll.draftSaved", saved.payeeName));
        } catch (error) {
            setErrors(applyServerErrors(error, form.setError, FIELDS));
        }
    });

    const confirmValidate = () => {
        modal.confirm({
            title: t("payroll.validate.title", p.payeeName),
            content: t("payroll.validate.confirm", monthLabel(p.period), money(p.gross), money(p.netPayable)),
            okText: t("payroll.validate"),
            onOk: async () => {
                setErrors([]);
                try {
                    setCurrent(await validate.mutateAsync({ id: p.id, expectedGross: p.gross, expectedNetPayable: p.netPayable }));
                    void message.success(t("payroll.validated"));
                } catch (error) {
                    setErrors([errorMessage(error)]);
                    // the control recomputation may have updated the draft: show it as stored
                    setCurrent(await fetchPayslip(p.id));
                    void client.invalidateQueries({ queryKey: ["payroll"] });
                }
            },
        });
    };

    const lineColumns = [
        { title: t("payroll.line.name"), dataIndex: "name" },
        { title: t("payroll.line.base"), key: "base", align: "right" as const, render: (_: unknown, l: PayslipLine) => money(l.base) },
        { title: t("payroll.line.rate"), key: "rate", align: "right" as const, render: (_: unknown, l: PayslipLine) => percent(l.rateBp) },
        { title: t("payroll.line.employee"), key: "employee", align: "right" as const,
            render: (_: unknown, l: PayslipLine) => (l.payer === "EMPLOYEE" ? money(l.amount) : "") },
        { title: t("payroll.line.employer"), key: "employer", align: "right" as const,
            render: (_: unknown, l: PayslipLine) => (l.payer === "EMPLOYER" ? money(l.amount) : "") },
    ];

    const footer = (
        <div style={{ display: "flex", justifyContent: "space-between", gap: 8, flexWrap: "wrap" }}>
            <Space wrap>
                {control.editable && (p.status === "DRAFT" || p.status === "VALIDATED") && (
                    <Button danger icon={<CloseCircleOutlined />} onClick={() => setCancelling(true)}>{t("payroll.cancel")}</Button>
                )}
                {control.editable && p.status === "PAID" && (
                    <Button icon={<RollbackOutlined />} onClick={() => setReversing(true)}>{t("payroll.unpay")}</Button>
                )}
            </Space>
            <Space wrap>
                <Button onClick={onClose}>{t("common.close")}</Button>
                {editable && (
                    <>
                        <Button loading={save.isPending} onClick={() => void submit()}>{t("common.save")}</Button>
                    </>
                )}
                {draft && control.editable && (
                    <Button type="primary" icon={<CheckOutlined />} loading={validate.isPending} onClick={confirmValidate}>
                        {t("payroll.validate")}
                    </Button>
                )}
                {p.status === "VALIDATED" && control.editable && (
                    <Button type="primary" icon={<DollarOutlined />} onClick={() => setPaying(true)}>{t("payroll.pay")}</Button>
                )}
            </Space>
        </div>
    );

    return (
        <Drawer open={payslip !== null} onClose={onClose} size={720} destroyOnHidden footer={footer}
                title={<Space>{p.payeeName}{p.jobTitle && <Typography.Text type="secondary">{p.jobTitle}</Typography.Text>}<Typography.Text type="secondary">{monthLabel(p.period)}</Typography.Text><PayslipStatusTag status={p.status} /></Space>}>
            {errors.map((e) => <Alert key={e} type="error" showIcon style={{ marginBottom: 12 }} title={e} />)}
            {draft && <Alert type="info" showIcon style={{ marginBottom: 12 }} title={t(employee ? "payroll.draft.live.employee" : "payroll.draft.live")} />}
            {p.warnings.map((w) => <Alert key={w} type="warning" showIcon style={{ marginBottom: 12 }} title={t(w)} />)}
            {p.status === "CANCELLED" && p.cancelReason && (
                <Alert type="info" showIcon style={{ marginBottom: 12 }} title={t("payroll.cancelledBecause", p.cancelReason)} />
            )}

            <Descriptions size="small" column={1} bordered title={t("payroll.calculation")}>
                <Descriptions.Item label={t("payroll.scheme")}>
                    {t(`enum.PayScheme.${p.payScheme}`)}
                    {p.commissionBp !== null && ` · ${percent(p.commissionBp)}`}
                </Descriptions.Item>
                {p.commissionBp !== null && <Descriptions.Item label={t("payroll.base")}>{money(p.collectionsBase)}</Descriptions.Item>}
                {(p.fixedPart !== 0 || p.fixedDays < p.monthDays) && p.fixedSalary !== null && (
                    <Descriptions.Item label={t("payroll.fixed")}>
                        {money(p.fixedPart)}
                        {p.fixedDays < p.monthDays && (
                            <Typography.Text type="secondary"> · {t("payroll.fixed.prorata", money(p.fixedSalary), p.fixedDays, p.monthDays)}</Typography.Text>
                        )}
                    </Descriptions.Item>
                )}
                {p.commissionBp !== null && <Descriptions.Item label={t("payroll.commission")}>{money(p.commission)}</Descriptions.Item>}
                {p.adjustment !== 0 && (
                    <Descriptions.Item label={t("payroll.adjustment")}>{money(p.adjustment)} — {p.adjustmentReason}</Descriptions.Item>
                )}
                <Descriptions.Item label={<Typography.Text strong>{t("payroll.gross")}</Typography.Text>}>
                    <Typography.Text strong>{money(p.gross)}</Typography.Text>
                </Descriptions.Item>
            </Descriptions>

            {p.lines.length > 0 && (
                <Table<PayslipLine> style={{ marginTop: 16 }} size="small" rowKey="code" pagination={false} columns={lineColumns}
                                    dataSource={p.lines} />
            )}

            <Descriptions size="small" column={1} bordered style={{ marginTop: 16 }}>
                <Descriptions.Item label={t("payroll.employeeContributions")}>{money(p.employeeContributions)}</Descriptions.Item>
                <Descriptions.Item label={t("payroll.its", p.itsParts.toLocaleString("fr-FR"))}>{money(p.its)}</Descriptions.Item>
                <Descriptions.Item label={t("payroll.netBefore")}>{money(p.netBeforeRecoveries)}</Descriptions.Item>
                {!employee && <Descriptions.Item label={t("payroll.recovery.advance")}>{money(p.advanceRecovered)}</Descriptions.Item>}
                {!employee && <Descriptions.Item label={t("payroll.recovery.shortage")}>{money(p.shortageRecovered)}</Descriptions.Item>}
                {!employee && <Descriptions.Item label={t("payroll.recovery.otherDebt")}>{money(p.otherDebtRecovered)}</Descriptions.Item>}
                {p.recoveryNote && <Descriptions.Item label={t("payroll.recoveryNote")}>{p.recoveryNote}</Descriptions.Item>}
                <Descriptions.Item label={<Typography.Text strong>{t("payroll.netPayable")}</Typography.Text>}>
                    <Typography.Text strong style={{ fontSize: 16 }}>{money(p.netPayable)}</Typography.Text>
                </Descriptions.Item>
                <Descriptions.Item label={t("payroll.employerCharges")}>{money(p.employerCharges)}</Descriptions.Item>
                <Descriptions.Item label={t("payroll.employerCost")}>{money(p.employerCost)}</Descriptions.Item>
                {p.validatedAt && (
                    <Descriptions.Item label={t("payroll.validatedBy")}>{p.validatedBy} · {formatDate(p.validatedAt)}</Descriptions.Item>
                )}
                {p.status === "PAID" && (
                    <Descriptions.Item label={t("payroll.paidOn")}>
                        {formatDate(p.paidDate)}{p.accountName ? ` · ${p.accountName}` : ""}{p.paymentReference ? ` · ${p.paymentReference}` : ""}
                    </Descriptions.Item>
                )}
            </Descriptions>

            {editable && (
                <>
                    <Divider titlePlacement="start">{t("payroll.section.adjustment")}</Divider>
                    {!employee && <Typography.Paragraph type="secondary">
                        {t("payroll.debts", money(p.debts.shortage), money(p.debts.advance), money(p.debts.otherDebt))}
                    </Typography.Paragraph>}
                    <Form layout="vertical" onFinish={() => void submit()}>
                        <Row gutter={16}>
                            <Col span={12}>
                                <Field control={form.control} name="adjustment" label={t("payroll.adjustment")} help={t("payroll.adjustment.help")}>
                                    {(f) => <MoneyInput id="adjustment" value={f.value} onChange={f.onChange} onBlur={f.onBlur}
                                                        min={-Number.MAX_SAFE_INTEGER} />}
                                </Field>
                            </Col>
                            <Col span={12}>
                                <Field control={form.control} name="adjustmentReason" label={t("payroll.adjustmentReason")}>
                                    {(f) => <Input {...f} id="adjustmentReason" maxLength={300} />}
                                </Field>
                            </Col>
                            {!employee && (<>
                                <Col span={8}>
                                    <Field control={form.control} name="advanceRecovered" label={t("payroll.recovery.advance")}
                                           help={p.maxAdvance !== null ? t("payroll.recovery.max", money(p.maxAdvance)) : undefined}>
                                        {(f) => <MoneyInput id="advanceRecovered" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                                    </Field>
                                </Col>
                                <Col span={8}>
                                    <Field control={form.control} name="shortageRecovered" label={t("payroll.recovery.shortage")}
                                           help={p.maxShortage !== null ? t("payroll.recovery.max", money(p.maxShortage)) : undefined}>
                                        {(f) => <MoneyInput id="shortageRecovered" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                                    </Field>
                                </Col>
                                <Col span={8}>
                                    <Field control={form.control} name="otherDebtRecovered" label={t("payroll.recovery.otherDebt")}
                                           help={p.maxOtherDebt !== null ? t("payroll.recovery.max", money(p.maxOtherDebt)) : undefined}>
                                        {(f) => <MoneyInput id="otherDebtRecovered" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                                    </Field>
                                </Col>
                                <Col span={24}>
                                    <Field control={form.control} name="recoveryNote" label={t("payroll.recoveryNote")} help={t("payroll.recoveryNote.help")}>
                                        {(f) => <Input.TextArea {...f} id="recoveryNote" maxLength={300} autoSize={{ minRows: 2 }} />}
                                    </Field>
                                </Col>
                            </>)}
                        </Row>
                    </Form>
                </>
            )}

            <PaymentModal open={paying} title={t("payroll.pay")} text={t("payroll.payment.subtitle")} amount={p.netPayable}
                          currency={p.currency} referenceHelp={t("payroll.payment.reference.help")} onClose={() => setPaying(false)}
                          onSubmit={async (v) => {
                              const paid = await pay.mutateAsync({ id: p.id, request: v });
                              setCurrent(paid);
                              void message.success(t("payroll.paid", paid.payeeName));
                          }} />
            <ReasonModal open={cancelling} title={t("payroll.cancel.title")}
                         text={p.status === "VALIDATED" ? t("payroll.cancel.textValidated") : t("payroll.cancel.text")}
                         okText={t("payroll.cancel")} onClose={() => setCancelling(false)}
                         onSubmit={async (reason) => {
                             setCurrent(await cancel.mutateAsync({ id: p.id, reason }));
                             void message.success(t("payroll.cancelled"));
                         }} />
            <ReasonModal open={reversing} title={t("payroll.unpay.title")} text={t("payroll.unpay.text")} okText={t("payroll.unpay")}
                         onClose={() => setReversing(false)}
                         onSubmit={async (reason) => {
                             setCurrent(await reversePayment.mutateAsync({ id: p.id, reason }));
                             void message.success(t("payroll.unpaid"));
                         }} />
        </Drawer>
    );
}
