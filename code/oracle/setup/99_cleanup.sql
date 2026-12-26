-- Removes everything by dropping the practice user. Run as SYSTEM.
-- CASCADE deletes every object owned by INTERVIEW, including anything you added yourself.
DROP USER interview CASCADE;
