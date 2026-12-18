-- Все существующие и новые читатели получают обычную роль
ALTER TABLE users ADD COLUMN role VARCHAR(20) NOT NULL DEFAULT 'READER'
    CHECK (role IN ('READER', 'ADMIN'));
