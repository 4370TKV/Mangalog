-- Справочники общие для всех произведений
CREATE TABLE authors (
    id BIGSERIAL PRIMARY KEY,
    name TEXT NOT NULL UNIQUE
);

CREATE TABLE genres (
    id BIGSERIAL PRIMARY KEY,
    name TEXT NOT NULL UNIQUE
);

CREATE TABLE manga (
    id BIGSERIAL PRIMARY KEY,
    title TEXT NOT NULL,
    description TEXT,
    release_year INTEGER NOT NULL,
    status TEXT NOT NULL CHECK (status IN ('Выходит', 'Завершена', 'Приостановлена'))
);

-- Составной ключ запрещает повтор связи, внешний ключ защищает используемый справочник
CREATE TABLE manga_authors (
    manga_id BIGINT REFERENCES manga(id) ON DELETE CASCADE,
    author_id BIGINT REFERENCES authors(id) ON DELETE RESTRICT,
    PRIMARY KEY (manga_id, author_id)
);

CREATE TABLE manga_genres (
    manga_id BIGINT REFERENCES manga(id) ON DELETE CASCADE,
    genre_id BIGINT REFERENCES genres(id) ON DELETE RESTRICT,
    PRIMARY KEY (manga_id, genre_id)
);

CREATE INDEX manga_authors_by_author ON manga_authors (author_id, manga_id);
CREATE INDEX manga_genres_by_genre ON manga_genres (genre_id, manga_id);
