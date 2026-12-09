package org.gu.fms.server.payroll;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.gu.fms.domain.common.Percent;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.payroll.ContributionGroup;
import org.gu.fms.domain.payroll.ContributionPayer;
import org.gu.fms.domain.payroll.PayslipLine;
import org.gu.fms.server.platform.crud.Inputs;

/** A contribution line copied on a payslip; inserted and deleted while the payslip is a draft, never updated. */
@Entity
@Table(name = "payslip_line")
public class PayslipLineEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Column(name = "payslip_id", nullable = false, updatable = false)
    private Long payslipId;

    @Column(nullable = false, updatable = false)
    private int position;

    @Column(nullable = false, updatable = false, length = 40)
    private String code;

    @Column(nullable = false, updatable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "contribution_group", nullable = false, updatable = false, length = 15)
    private ContributionGroup group;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 10)
    private ContributionPayer payer;

    @Column(nullable = false, updatable = false)
    private long base;

    @Column(name = "rate_bp", nullable = false, updatable = false)
    private int rateBp;

    @Column(nullable = false, updatable = false)
    private long amount;

    protected PayslipLineEntity() {
    }

    public PayslipLineEntity(long organisationId, long payslipId, int position, PayslipLine line) {
        this.organisationId = organisationId;
        this.payslipId = payslipId;
        this.position = position;
        this.code = line.code();
        this.name = line.name();
        this.group = line.group();
        this.payer = line.payer();
        this.base = line.base().minor();
        this.rateBp = Inputs.basisPoints(line.rate());
        this.amount = line.amount().minor();
    }

    public PayslipLine toDomain(CurrencyUnit currency) {
        Percent rate = Inputs.ofBasisPoints(rateBp);
        return new PayslipLine(code, name, group, payer, Money.of(base, currency), rate, Money.of(amount, currency));
    }

    public Long getPayslipId() { return payslipId; }
    public int getPosition() { return position; }
}
