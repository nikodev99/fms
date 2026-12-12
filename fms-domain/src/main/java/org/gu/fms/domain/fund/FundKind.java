package org.gu.fms.domain.fund;

/**
 * Nature d'un GL (enveloppe affectée sur la trésorerie réelle, ADR SaaS-009). Le GL du propriétaire n'est pas une
 * ligne : c'est le reste, trésorerie consolidée − somme des autres GL.
 */
public enum FundKind {
    /** Une règle de provision (entretien, assurance, réserve…). */
    PROVISION,
    /** Les salaires (chauffeurs et employés) : un seul par organisation. */
    PAYROLL,
    /** Un emprunt : seul ce GL (ou celui du propriétaire) rembourse ses échéances. */
    LOAN,
    /**
     * Les taxes (ADR SaaS-010) : charges patronales, retenues des bulletins (CNSS salariale, ITS) à reverser et impôts
     * de l'entreprise. Un seul par organisation.
     */
    TAX
}
