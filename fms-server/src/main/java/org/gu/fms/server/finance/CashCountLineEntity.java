package org.gu.fms.server.finance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.gu.fms.domain.finance.CashCountLine;
import org.gu.fms.domain.finance.CashDenomination;

/** Notes or coins of one value counted at a closing of a cash account; written with the closing, never changed. */
@Entity
@Table(name = "cash_count_line")
public class CashCountLineEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    @Column(name = "closing_id", nullable = false, updatable = false)
    private Long closingId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 4)
    private CashDenomination.Kind kind;

    @Column(name = "face_value", nullable = false, updatable = false)
    private long faceValue;

    @Column(nullable = false, updatable = false)
    private long quantity;

    protected CashCountLineEntity() {
    }

    public CashCountLineEntity(long organisationId, long closingId, CashCountLine line) {
        this.organisationId = organisationId;
        this.closingId = closingId;
        this.kind = line.kind();
        this.faceValue = line.value();
        this.quantity = line.quantity();
    }

    public CashCountLine toDomain() {
        return new CashCountLine(kind, faceValue, quantity);
    }

    public Long getClosingId() { return closingId; }
}
