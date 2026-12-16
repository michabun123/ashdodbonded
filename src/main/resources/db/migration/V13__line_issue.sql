-- An employee recorded a problem with the item (missing, less, more, damaged); the note of the line says what it is.
ALTER TABLE tally_line ADD COLUMN issue BOOLEAN DEFAULT FALSE NOT NULL;
