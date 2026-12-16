-- A note for every item, and the approval that an item is complete.
ALTER TABLE tally_line ADD COLUMN note VARCHAR(500);
ALTER TABLE tally_line ADD COLUMN approved BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE tally_line ADD COLUMN approved_by VARCHAR(100);
ALTER TABLE tally_line ADD COLUMN approved_at TIMESTAMP WITH TIME ZONE;

-- Items counted before this release need no approval afterwards. The flag alone means nothing: an item is completed only
-- when its count equals the declared quantity as well.
UPDATE tally_line SET approved = TRUE WHERE counts IS NOT NULL AND counts <> '';
