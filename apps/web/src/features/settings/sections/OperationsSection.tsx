import { Col, DatePicker, Row, Select } from "antd";
import dayjs from "dayjs";
import { useSettingsSection, SettingsCard } from "../SettingsForm";
import { CLOSING_FREQUENCIES, type ClosingFrequency, type OperationsForm } from "../api.ts";
import { Field } from "@/components/Field";
import { API_DATE_FORMAT, DATE_FORMAT, formatDate } from "@/lib/format.ts";
import { t } from "@/i18n/t.ts";

interface Values {
    startDate: string | null;
    frequency: ClosingFrequency | null;
}

/** Settings › General › Start and closings (desktop OperationsSection, owner only). */
export function OperationsSection() {
    const state = useSettingsSection<OperationsForm, Values>({
        name: "operations",
        section: "OPERATIONS",
        toValues: (f) => ({ startDate: f.startDate, frequency: f.frequency }),
        toBody: (v, loaded) => ({ version: loaded.version, startDate: v.startDate, frequency: v.frequency }),
        fields: ["startDate", "frequency"],
        savedKey: "operations.saved",
    });
    const loaded = state.loaded;
    const { control } = state.form;
    const latest = loaded?.firstRecordDate ? dayjs(loaded.firstRecordDate) : dayjs(loaded?.today);
    const startHelp = loaded?.startLocked
        ? t("operations.startDate.locked")
        : loaded?.firstRecordDate
            ? t("operations.startDate.helpRecords", formatDate(loaded.firstRecordDate))
            : t("operations.startDate.help");

    return (
        <SettingsCard titleKey="settings.operations" descriptionKey="operations.description" section="OPERATIONS" state={state}>
            <div className="fms-form-section">{t("operations.section.start")}</div>
            <Row gutter={16}>
                <Col xs={24} md={12}>
                    <Field control={control} name="startDate" label={t("operations.startDate")} help={startHelp} required>
                        {(f) => (
                            <DatePicker
                                id="startDate"
                                value={f.value ? dayjs(f.value) : null}
                                onChange={(d) => f.onChange(d ? d.format(API_DATE_FORMAT) : null)}
                                format={DATE_FORMAT}
                                placeholder={t("common.datePrompt")}
                                disabled={loaded?.startLocked}
                                disabledDate={(d) => d.isAfter(latest, "day")}
                                style={{ width: "100%" }}
                            />
                        )}
                    </Field>
                </Col>
            </Row>
            <div className="fms-form-section">{t("operations.section.closing")}</div>
            <Row gutter={16}>
                <Col xs={24} md={12}>
                    <Field control={control} name="frequency" label={t("operations.frequency")} help={t("operations.frequency.help")} required>
                        {(f) => (
                            <Select id="frequency" value={f.value ?? undefined} onChange={f.onChange}
                                    options={CLOSING_FREQUENCIES.map((c) => ({ value: c, label: t(`enum.ClosingFrequency.${c}`) }))} />
                        )}
                    </Field>
                </Col>
            </Row>
        </SettingsCard>
    );
}
