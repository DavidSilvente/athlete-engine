-- Rejections are stored with the Athlete's optional reason, in their own words (#6).
alter table adjustment add column rejection_reason text;
alter table adjustment add constraint adjustment_rejection_reason_only_if_rejected
  check (rejection_reason is null or status = 'REJECTED');
