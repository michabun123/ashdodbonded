-- Common damage remarks: offered in the damage fields, kept by the admin, added to by everyone from a report.
-- Reports keep the remark as plain text, so this list can change without changing them.
CREATE TABLE common_damage (
    id         BIGSERIAL    PRIMARY KEY,
    text       VARCHAR(200) NOT NULL,
    sort_order INT          NOT NULL DEFAULT 0,
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_common_damage_text UNIQUE (text)
);

INSERT INTO common_damage (text, sort_order) VALUES
    ('קרטון קרוע', 10),
    ('קרטון מעוך', 20),
    ('קרטון רטוב', 30),
    ('אריזה פתוחה', 40),
    ('משטח שבור', 50),
    ('ארגז שבור', 60),
    ('דליפה', 70),
    ('חלודה', 80),
    ('תכולה פגומה', 90);
