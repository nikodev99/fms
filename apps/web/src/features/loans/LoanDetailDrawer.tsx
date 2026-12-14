import { useState } from "react";
import { Alert, App, Button, Checkbox, Descriptions, Drawer, Form, Modal, Progress, Select, Space, Table, Tag, Typography,
    type TableColumnsType } from "antd";
import { CloseCircleOutlined, DollarOutlined, EditOutlined, HistoryOutlined, RollbackOutlined, UndoOutlined } from "@ant-design/icons";
import {
    useCancelLoan, useLoan, usePayInstalment, useReverseInstalment, useSettleBeforeStart, useUndoSettlements,
} from "./api";
import type { Instalment, Loan } from "./types";
import type { LoanStatement } from "../reports/types";
import { LoanStatusTag } from "./LoanStatusTag";
import { PaymentModal } from "@/components/finance/PaymentModal";
import { ReasonModal } from "@/components/finance/ReasonModal";
import { useModuleAccess } from "@/components/fleet/access";
import { errorMessage } from "@/lib/errors";
import { formatBp, formatDate, formatMoney } from "@/lib/format";
import { useLoanStatement } from "../reports/api";
import { useFeature } from "../settings/access";
import { useSession } from "@/lib/session";
import { t } from "@/i18n/t";

function InstalmentTag({ i }: { i: Instalment }) {
    if (i.status === "DUE" && i.overdue) return <Tag color="red">{t("loan.status.overdue")}</Tag>;
    const colors: Record<Instalment["status"], string | undefined> = {
        DUE: "gold", PAID: "green", CANCELLED: undefined, SETTLED_BEFORE_START: "cyan",
    };
    return <Tag color={colors[i.status]}>{t(`enum.InstalmentStatus.${i.status}`)}</Tag>;
}

/** A loan, its schedule and what can be done with it: pay the next instalment, reverse the last payment, cancel. */
export function LoanDetailDrawer({ loanId, onEdit, onClose }: {
    loanId: number | null;
    onEdit: (loan: Loan) => void;
    onClose: () => void;
}) {
    const { message } = App.useApp();
    const loanQuery = useLoan(loanId);
    const record = useModuleAccess("LOANS");
    const treasury = useModuleAccess("TREASURY");
    const control = useModuleAccess("TREASURY_CONTROL");
    const pay = usePayInstalment();
    const reverse = useReverseInstalment();
    const cancel = useCancelLoan();
    const settle = useSettleBeforeStart();
    const undo = useUndoSettlements();
    const [paying, setPaying] = useState<Instalment | null>(null);
    const [reversing, setReversing] = useState<Instalment | null>(null);
    const [cancelling, setCancelling] = useState(false);
    const [settling, setSettling] = useState(false);
    const [upTo, setUpTo] = useState<number | null>(null);
    const [undoing, setUndoing] = useState(false);
    const [error, setError] = useState<string | null>(null);
    const loan = loanQuery.data;
    // advanced loans (Standard): the loan's fund and its statement; an instalment is paid by that fund or the owner's
    const { me } = useSession();
    const advanced = useFeature("advanced_loans");
    const reader = me?.role === "OWNER" || me?.role === "ACCOUNTANT";
    const statement = useLoanStatement(loanId, advanced.entitled && reader);
    const [fromOwner, setFromOwner] = useState(false);

    const money = (v: number) => formatMoney(v, loan?.currency ?? "XAF");
    const active = loan?.status === "ACTIVE";
    const lastPaid = loan?.instalments.filter((i) => i.status === "PAID").at(-1) ?? null;
    const nextDue = loan?.instalments.find((i) => i.status === "DUE") ?? null;
    const settleable = loan?.instalments.filter((i) => i.status === "DUE").slice(0, loan.settleable) ?? [];

    const columns: TableColumnsType<Instalment> = [
        { title: "N°", dataIndex: "seq", width: 56 },
        { title: t("loan.instalment.dueDate"), dataIndex: "dueDate", render: (v: string) => formatDate(v) },
        { title: t("loan.instalment.principal"), key: "p", align: "right", render: (_, i) => <span className="fms-nowrap">{money(i.principal)}</span> },
        { title: t("loan.instalment.interest"), key: "i", align: "right", render: (_, i) => <span className="fms-nowrap">{money(i.interest)}</span> },
        { title: t("loan.instalment.insurance"), key: "a", align: "right", render: (_, i) => <span className="fms-nowrap">{money(i.insurance)}</span> },
        { title: t("loan.instalment.total"), key: "t", align: "right",
            render: (_, i) => <Typography.Text strong className="fms-nowrap">{money(i.total)}</Typography.Text> },
        { title: t("loan.instalment.balance"), key: "b", align: "right", render: (_, i) => <span className="fms-nowrap">{money(i.balanceAfter)}</span> },
        { title: t("loan.instalment.status"), key: "s", render: (_, i) => (
                <Space orientation="vertical" size={0}>
                    <InstalmentTag i={i} />
                    {i.paidOn && <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                        {t("loan.instalment.paidOn", formatDate(i.paidOn))}{i.accountName ? ` · ${i.accountName}` : ""}
                    </Typography.Text>}
                </Space>
            ) },
        { title: "", key: "actions", align: "right", render: (_, i) => {
                if (active && treasury.editable && nextDue && i.id === nextDue.id) {
                    return <Button size="small" type="primary" icon={<DollarOutlined />} onClick={() => setPaying(i)}>{t("loan.payShort")}</Button>;
                }
                if (control.editable && lastPaid && i.id === lastPaid.id) {
                    return <Button size="small" icon={<RollbackOutlined />} onClick={() => setReversing(i)}>{t("loan.reverseShort")}</Button>;
                }
                return null;
            } },
    ];

    const footer = loan && (
        <div style={{ display: "flex", justifyContent: "space-between", gap: 8, flexWrap: "wrap" }}>
            <Space wrap>
                {control.editable && loan.status !== "CANCELLED" && loan.paidCount + loan.settledCount === 0 && (
                    <Button danger icon={<CloseCircleOutlined />} onClick={() => setCancelling(true)}>{t("loan.cancel")}</Button>
                )}
                {control.editable && active && loan.settleable > 0 && (
                    <Button icon={<HistoryOutlined />} onClick={() => { setUpTo(settleable.at(-1)?.seq ?? null); setSettling(true); }}>
                        {t("loan.settle")}
                    </Button>
                )}
                {control.editable && loan.settledCount > 0 && loan.status !== "CANCELLED" && (
                    <Button icon={<UndoOutlined />} onClick={() => setUndoing(true)}>{t("loan.settle.undo")}</Button>
                )}
            </Space>
            <Space>
                <Button onClick={onClose}>{t("common.close")}</Button>
                {record.editable && loan.status === "ACTIVE" && (
                    <Button type="primary" icon={<EditOutlined />} onClick={() => onEdit(loan)}>{t("common.edit")}</Button>
                )}
            </Space>
        </div>
    );

    return (
        <Drawer open={loanId !== null} onClose={onClose} size={920} destroyOnHidden footer={footer}
                title={loan ? <Space>{loan.label}<LoanStatusTag loan={loan} /></Space> : t("nav.loans")}>
            {loanQuery.error && <Alert type="error" showIcon title={errorMessage(loanQuery.error)} />}
            {error && <Alert type="error" showIcon closable={{ onClose: () => setError(null) }} style={{ marginBottom: 12 }} title={error} />}
            {loan && (
                <>
                    {loan.status === "CANCELLED" && (
                        <Alert type="info" showIcon style={{ marginBottom: 12 }} title={t("loan.cancelledBecause", loan.cancelReason ?? "")} />
                    )}
                    {loan.overdueCount > 0 && (
                        <Alert type="error" showIcon style={{ marginBottom: 12 }}
                               title={t("loan.overdue", loan.overdueCount, money(loan.overdueAmount))} />
                    )}
                    <Descriptions size="small" bordered column={2} style={{ marginBottom: 16 }}>
                        <Descriptions.Item label={t("loan.principal")}>{money(loan.principal)}</Descriptions.Item>
                        <Descriptions.Item label={t("loan.outstanding")}><Typography.Text strong>{money(loan.outstanding)}</Typography.Text></Descriptions.Item>
                        <Descriptions.Item label={t("loan.annualRate")}>
                            {loan.annualRate.toLocaleString("fr-FR")} %
                            {loan.impliedRate !== null && ` · ${t("loan.impliedRate", loan.impliedRate.toLocaleString("fr-FR", { maximumFractionDigits: 2 }))}`}
                        </Descriptions.Item>
                        <Descriptions.Item label={t("loan.term")}>
                            {t("loan.term.value", loan.termCount, t(`enum.LoanFrequency.${loan.frequency}`))}
                        </Descriptions.Item>
                        <Descriptions.Item label={t("loan.instalmentAmount")}>{money(loan.instalmentTotal)}</Descriptions.Item>
                        <Descriptions.Item label={t("loan.progress")}>{t("loan.progress.value", loan.paidCount + loan.settledCount, loan.termCount)}</Descriptions.Item>
                        <Descriptions.Item label={t("loan.totalInterest")}>{money(loan.totalInterest)}</Descriptions.Item>
                        <Descriptions.Item label={t("loan.totalInsurance")}>{money(loan.totalInsurance)}</Descriptions.Item>
                        <Descriptions.Item label={t("loan.disbursementAccount")}>
                            {loan.disbursementAccountName ? `${loan.disbursementAccountName} · ${formatDate(loan.disbursementDate)}` : t("loan.noDisbursement")}
                        </Descriptions.Item>
                        {loan.upfrontFees > 0 && (
                            <>
                                <Descriptions.Item label={t("loan.upfrontFees")}>{money(loan.upfrontFees)}</Descriptions.Item>
                                <Descriptions.Item label={t("loan.received")}>{money(loan.received)}</Descriptions.Item>
                            </>
                        )}
                        <Descriptions.Item label={t("loan.vehicles")}>{loan.registrations.join(", ") || t("loan.vehicles.none")}</Descriptions.Item>
                        {loan.settledCount > 0 && (
                            <Descriptions.Item label={t("loan.settledBeforeStart")} span={2}>
                                {t("loan.settledBeforeStart.value", loan.settledCount)}
                            </Descriptions.Item>
                        )}
                        {loan.purpose && <Descriptions.Item label={t("loan.purpose")} span={2}>{loan.purpose}</Descriptions.Item>}
                        {loan.notes && <Descriptions.Item label={t("loan.notes")} span={2}>{loan.notes}</Descriptions.Item>}
                    </Descriptions>
                    {statement.data && <StatementBlock s={statement.data} />}
                    <Table<Instalment> rowKey="id" size="small" columns={columns} dataSource={loan.instalments}
                                       pagination={loan.instalments.length > 24 ? { pageSize: 24 } : false} scroll={{ x: 820 }}
                                       rowClassName={(i) => (i.status === "CANCELLED" ? "fms-row-muted" : "")} />
                    <PaymentModal open={paying !== null} title={paying ? t("loan.pay.title", paying.seq, loan.termCount) : ""}
                                  text={paying ? t("loan.pay.text", formatDate(paying.dueDate), money(paying.principal), money(paying.interest),
                                      money(paying.insurance)) : ""}
                                  amount={paying?.total ?? 0} currency={loan.currency} accountLabel={t("loan.payment.account")}
                                  extra={statement.data && statement.data.fundBalance !== null && control.editable ? (
                                      <Form.Item help={t("loan.pay.fromOwner.help", money(statement.data.fundBalance))}>
                                          <Checkbox checked={fromOwner} onChange={(e) => setFromOwner(e.target.checked)}>{t("loan.pay.fromOwner")}</Checkbox>
                                      </Form.Item>
                                  ) : undefined}
                                  onClose={() => { setPaying(null); setFromOwner(false); }}
                                  onSubmit={async (v) => {
                                      await pay.mutateAsync({ instalmentId: paying!.id, request: { ...v, fromOwner } });
                                      void message.success(t("loan.paid", paying!.seq));
                                  }} />
                    <ReasonModal open={reversing !== null} title={t("loan.reversePayment.title")}
                                 text={reversing ? t("loan.reversePayment.message", reversing.seq, money(reversing.total)) : ""}
                                 okText={t("loan.reversePayment.confirm")} onClose={() => setReversing(null)}
                                 onSubmit={async (reason) => {
                                     await reverse.mutateAsync({ instalmentId: reversing!.id, reason });
                                     void message.success(t("loan.paymentReversed", reversing!.seq));
                                 }} />
                    <ReasonModal open={cancelling} title={t("loan.cancel.title")} text={t("loan.cancel.message")}
                                 okText={t("loan.cancel")} onClose={() => setCancelling(false)}
                                 onSubmit={async (reason) => {
                                     await cancel.mutateAsync({ id: loan.id, reason });
                                     void message.success(t("loan.cancelled"));
                                 }} />
                    <ReasonModal open={undoing} title={t("loan.settle.undo.title")} text={t("loan.settle.undo.text")}
                                 okText={t("loan.settle.undo")} onClose={() => setUndoing(false)}
                                 onSubmit={async (reason) => {
                                     await undo.mutateAsync({ id: loan.id, reason });
                                     void message.success(t("loan.settle.undone", loan.settledCount));
                                 }} />
                    <Modal open={settling} title={t("loan.settle")} okText={t("loan.settle.save")} confirmLoading={settle.isPending}
                           onCancel={() => setSettling(false)} destroyOnHidden
                           onOk={async () => {
                               if (upTo === null) return;
                               try {
                                   const updated = await settle.mutateAsync({ id: loan.id, upToSeq: upTo });
                                   void message.success(t("loan.settled", updated.settledCount));
                                   setSettling(false);
                               } catch (e) {
                                   setError(errorMessage(e));
                                   setSettling(false);
                               }
                           }}>
                        <Typography.Paragraph type="secondary">{t("loan.settle.help")}</Typography.Paragraph>
                        <Typography.Text>{t("loan.settle.upTo")}</Typography.Text>
                        <Select style={{ width: "100%", marginTop: 8 }} value={upTo ?? undefined} onChange={(v: number) => setUpTo(v)}
                                options={settleable.map((i) => ({ value: i.seq, label: t("loan.settle.option", i.seq, formatDate(i.dueDate), money(i.total)) }))} />
                        {upTo !== null && settleable.length > 0 && (
                            <Alert type="warning" showIcon style={{ marginTop: 12 }}
                                   title={t("loan.settle.confirmShort", settleable[0]?.seq ?? upTo, upTo)} />
                        )}
                    </Modal>
                </>
            )}
        </Drawer>
    );
}

/** Complete follow-up of the loan (advanced loans, Standard): paid, remaining, and how far its fund covers the next due. */
function StatementBlock({ s }: { s: LoanStatement }) {
    const money = (v: number) => formatMoney(v, s.currency);
    return (
        <Descriptions size="small" bordered column={2} style={{ marginBottom: 16 }} title={t("loan.statement")}>
            <Descriptions.Item label={t("loan.statement.paidPrincipal")}>{money(s.paidPrincipal)}</Descriptions.Item>
            <Descriptions.Item label={t("loan.statement.paidCost")}>{money(s.paidInterest + s.paidInsurance)}</Descriptions.Item>
            <Descriptions.Item label={t("loan.statement.remaining")}>{money(s.outstanding)}</Descriptions.Item>
            <Descriptions.Item label={t("loan.statement.remainingCost")}>{money(s.remainingInterest + s.remainingInsurance)}</Descriptions.Item>
            <Descriptions.Item label={t("loan.statement.dueCount")}>
                {t("loan.statement.dueCount.value", s.dueCount, formatDate(s.lastDueDate))}
            </Descriptions.Item>
            <Descriptions.Item label={t("loan.statement.next")}>
                {s.nextDueDate ? `${formatDate(s.nextDueDate)} · ${money(s.nextDueAmount ?? 0)}` : "—"}
            </Descriptions.Item>
            {s.fundBalance !== null && (
                <Descriptions.Item label={t("loan.statement.fund")} span={2}>
                    <Space size={8} wrap>
                        <Typography.Text strong type={s.fundBalance < 0 ? "danger" : undefined}>{money(s.fundBalance)}</Typography.Text>
                        {s.coverBp !== null && (
                            <>
                                <Progress percent={Math.min(100, s.coverBp / 100)} size="small" showInfo={false} style={{ width: 90 }}
                                          status={s.coverBp < 10_000 ? "exception" : "success"} />
                                <Typography.Text type="secondary">{t("loan.statement.cover", formatBp(s.coverBp, 0))}</Typography.Text>
                            </>
                        )}
                    </Space>
                </Descriptions.Item>
            )}
        </Descriptions>
    );
}
