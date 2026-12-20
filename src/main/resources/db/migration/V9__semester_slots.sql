-- Keep the old invariant for the entire legacy set. Different semesters may share a slot.
CREATE UNIQUE INDEX ux_legacy_schedule_slot ON schedule(course_id,group_name,day_of_week,starts_at)
 WHERE active AND group_name IS NOT NULL AND offering_id IS NULL;
CREATE UNIQUE INDEX ux_offering_schedule_slot ON schedule(offering_id,day_of_week,starts_at)
 WHERE active AND offering_id IS NOT NULL;
DROP INDEX ux_schedule_group_week_slot;
