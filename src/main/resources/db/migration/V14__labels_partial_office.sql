-- Labels (madbekot) are printed before an item is approved, one per pallet: the count they were printed for.
ALTER TABLE tally_line ADD COLUMN labels_printed INTEGER;
-- The item is finished with less than declared; the note of the line says why.
ALTER TABLE tally_line ADD COLUMN partial_done BOOLEAN DEFAULT FALSE NOT NULL;
-- What the employee wrote when the tally was closed; it is sent to the office.
ALTER TABLE tally_report ADD COLUMN closing_note VARCHAR(1000);

-- Items approved before this release stay approved without printing.
UPDATE tally_line SET labels_printed = (
    SELECT i.declared FROM sheet_item i JOIN tally_report r ON r.sheet_id = i.sheet_id
    WHERE r.id = tally_line.report_id AND i.line_no = tally_line.line_no)
WHERE approved = TRUE;

-- Settings the admin changes in the app.
CREATE TABLE app_setting (
    name          VARCHAR(50) PRIMARY KEY,
    setting_value VARCHAR(500)
);
INSERT INTO app_setting (name, setting_value) VALUES ('OFFICE_EMAIL', 'ablcl@ashdod-bonded.co.il');
