package org.gu.fms.server.org;

import jakarta.persistence.*;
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

    @Column(nullable = false, length = 3)
    private String currency = "XAF";

    @Column(name = "currency_digits", nullable = false)
    private short currencyDigits;

    @Column(name = "time_zone", nullable = false, length = 60)
    private String timeZone = "Africa/Brazzaville";

    /** ISO 3166-1 alpha-2 (Settings › Regional). */
    @Column(nullable = false, length = 2)
    private String country = "CG";

    @Version
    private long version;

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

    /** Company name (Settings › Company), kept equal to the organisation name shown in the application. */
    public void rename(String newName, Instant now) {
        this.name = newName;
        this.updatedAt = now;
    }

    /** Settings › Regional. The caller has checked that the currency may still change (no amount recorded). */
    public void changeRegion(String newCountry, CurrencyUnit newCurrency, ZoneId newZone, Instant now) {
        this.country = newCountry;
        this.currency = newCurrency.code();
        this.currencyDigits = (short) newCurrency.fractionDigits();
        this.timeZone = newZone.getId();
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
    public String getCountry() { return country; }
    public int getCurrencyDigits() { return currencyDigits; }
    public long getVersion() { return version; }
}