-- Proposals are no longer stored: each Evaluation makes them afresh and only the Athlete's
-- decision is kept (#63, ADR 0008). Pending rows were a cache of the latest Evaluation.
delete from adjustment where status = 'PENDING';
alter table adjustment add constraint adjustment_decided_only
  check (status in ('ACCEPTED', 'REJECTED'));
alter table adjustment alter column decided_at set not null;
