-- Common damages in every screen language, like the package types: text_en / text_ru are shown on English / Russian screens
-- (empty = the main text, which is Hebrew for the starting remarks). The starting remarks get their translations.
ALTER TABLE common_damage ADD COLUMN text_en VARCHAR(200);
ALTER TABLE common_damage ADD COLUMN text_ru VARCHAR(200);

UPDATE common_damage SET text_en = 'Torn carton',      text_ru = 'Коробка порвана'        WHERE text = 'קרטון קרוע';
UPDATE common_damage SET text_en = 'Crushed carton',   text_ru = 'Коробка помята'         WHERE text = 'קרטון מעוך';
UPDATE common_damage SET text_en = 'Wet carton',       text_ru = 'Коробка намокла'        WHERE text = 'קרטון רטוב';
UPDATE common_damage SET text_en = 'Open packaging',   text_ru = 'Упаковка вскрыта'       WHERE text = 'אריזה פתוחה';
UPDATE common_damage SET text_en = 'Broken pallet',    text_ru = 'Паллета сломана'        WHERE text = 'משטח שבור';
UPDATE common_damage SET text_en = 'Broken case',      text_ru = 'Ящик сломан'            WHERE text = 'ארגז שבור';
UPDATE common_damage SET text_en = 'Leakage',          text_ru = 'Протечка'               WHERE text = 'דליפה';
UPDATE common_damage SET text_en = 'Rust',             text_ru = 'Ржавчина'               WHERE text = 'חלודה';
UPDATE common_damage SET text_en = 'Damaged contents', text_ru = 'Содержимое повреждено'  WHERE text = 'תכולה פגומה';
