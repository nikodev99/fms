-- V15 — A provision for one vehicle only (Premium, ADR SaaS-013): owed on that vehicle's collections and paid by them
-- only. Null: the whole fleet, as before. Never edit this file once delivered: add a new migration.
alter table allocation_rule add column vehicle_id bigint;
alter table allocation_rule add constraint allocation_rule_vehicle_fk foreign key (organisation_id, vehicle_id)
    references vehicle (organisation_id, id);
create index allocation_rule_vehicle_idx on allocation_rule (organisation_id, vehicle_id) where vehicle_id is not null;
