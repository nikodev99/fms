package org.gu.fms.server.org;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.gu.fms.domain.money.CurrencyUnit;

import java.time.Instant;
import java.time.ZoneId;

/** Tenant: the fleet business that subscribes. Holds the currency and time zone used by its business rules. */
@Entity
@Table(name = "organization")
public class OrganizationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 3, columnDefinition = "default 'XAF'")
    private final String currency = "XAF";

    @Column(name = "currency_digits", nullable = false)
    private short currencyDigits;

    @Column(name = "time_zone", nullable = false, length = 60)
    private final String timeZone = "Africa/Brazzaville";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected OrganizationEntity() {
    }

    public OrganizationEntity(String name, Instant now) {
        this.name = name;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public CurrencyUnit currencyUnit() {
        return new CurrencyUnit(currency, currencyDigits);
    }

    public ZoneId zone() {
        return ZoneId.of(timeZone);
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getCurrency() { return currency; }
    public String getTimeZone() { return timeZone; }
}
