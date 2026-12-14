-- V16 (ADR SaaS-014): how the collections are shared out among the envelopes, and the payment of a document.
--
-- 1. Mode "day dues" (default): what a day does not cover is not carried. When the next day is validated, what stays
--    owed from earlier days is written off by a WAIVED due (negative, tied to the allocation that closed it), so that
--    "owed − received" stays the truth for every screen, alert and payslip regularisation.
alter table fund_due drop constraint fund_due_kind;
alter table fund_due add constraint fund_due_kind
    check (kind in ('SHARE', 'WITHHOLDING', 'REGULARISATION', 'WAIVED'));
alter table fund_due drop constraint fund_due_shape;
alter table fund_due add constraint fund_due_shape check (
    (kind = 'SHARE' and amount > 0 and allocation_id is not null and payslip_id is null)
        or (kind in ('WITHHOLDING', 'REGULARISATION') and amount <> 0 and payslip_id is not null
        and allocation_id is null)
        or (kind = 'WAIVED' and amount < 0 and allocation_id is not null and payslip_id is null));

-- 2. An outflow that pays a document (insurance, technical inspection, licence…) renews it: the new document records
--    the transaction that paid it. One document per payment.
alter table fleet_document add column transaction_id bigint;
alter table fleet_document add constraint fleet_document_transaction_fk foreign key (organisation_id, transaction_id)
    references financial_transaction (organisation_id, id);
create unique index fleet_document_transaction_uq on fleet_document (transaction_id) where transaction_id is not null;
