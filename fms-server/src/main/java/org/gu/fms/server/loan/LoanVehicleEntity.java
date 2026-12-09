package org.gu.fms.server.loan;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;

/** A vehicle financed by a loan. */
@Entity
@Table(name = "loan_vehicle")
public class LoanVehicleEntity {

    @Embeddable
    public static class Key implements Serializable {

        private static final long serialVersionUID = 1L;

        @Column(name = "loan_id", nullable = false)
        private Long loanId;

        @Column(name = "vehicle_id", nullable = false)
        private Long vehicleId;

        protected Key() {
        }

        public Key(Long loanId, Long vehicleId) {
            this.loanId = loanId;
            this.vehicleId = vehicleId;
        }

        public Long getLoanId() { return loanId; }
        public Long getVehicleId() { return vehicleId; }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(loanId, k.loanId) && Objects.equals(vehicleId, k.vehicleId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(loanId, vehicleId);
        }
    }

    @EmbeddedId
    private Key id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private Long organisationId;

    protected LoanVehicleEntity() {
    }

    public LoanVehicleEntity(long organisationId, long loanId, long vehicleId) {
        this.organisationId = organisationId;
        this.id = new Key(loanId, vehicleId);
    }

    public Long getLoanId() { return id.getLoanId(); }
    public Long getVehicleId() { return id.getVehicleId(); }
}
