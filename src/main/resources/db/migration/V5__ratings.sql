-- Один читатель может оставить одну оценку произведению независимо от коллекции
CREATE TABLE manga_ratings (
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    manga_id BIGINT NOT NULL REFERENCES manga(id) ON DELETE CASCADE,
    score INTEGER NOT NULL CHECK (score BETWEEN 1 AND 10),
    PRIMARY KEY (user_id, manga_id)
);

-- По этому индексу получаем оценки произведения для среднего рейтинга
CREATE INDEX manga_ratings_by_manga ON manga_ratings(manga_id);
