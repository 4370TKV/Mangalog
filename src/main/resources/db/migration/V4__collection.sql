-- Одна запись хранит статус чтения и отметку любимого для пользователя и манги
CREATE TABLE user_collection (
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    manga_id BIGINT NOT NULL REFERENCES manga(id) ON DELETE CASCADE,
    reading_status VARCHAR(20) NOT NULL
        CHECK (reading_status IN ('PLANNED', 'READING', 'COMPLETED', 'DROPPED')),
    favorite BOOLEAN NOT NULL DEFAULT false,
    PRIMARY KEY (user_id, manga_id)
);

-- Индекс помогает найти коллекции при удалении произведения
CREATE INDEX user_collection_by_manga ON user_collection (manga_id);
