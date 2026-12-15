package mangalog.repository;

import mangalog.model.Author;
import mangalog.model.Genre;
import mangalog.model.Manga;
import mangalog.model.ReadingStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Репозиторий читает каталог и карточку одним запросом к PostgreSQL
@Repository
public class MangaRepository {
	// Общий расчёт рейтинга используем и для рекомендаций
	static final String RATING_JOIN = """
				LEFT JOIN (
				    SELECT manga_id, ROUND(AVG(score), 1) AS average_rating, COUNT(*) AS rating_count
				    FROM manga_ratings GROUP BY manga_id
				) r ON r.manga_id = m.id
				""";
	private final JdbcTemplate jdbc;

	public MangaRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	// Одним запросом получаем список или карточку вместе с авторами и жанрами
	public List<Manga> find(String query, Long genreId, Long authorId, String sort, Long mangaId) {
		return find(query, genreId, authorId, sort, mangaId, null, null, false);
	}

	// Повторно используем поиск и сборку связей, ограничивая список личной коллекцией
	public List<Manga> findCollection(String username, String query, Long genreId, Long authorId,
			ReadingStatus status, boolean favorites) {
		return findCollection(username, query, genreId, authorId, status, favorites, "title");
	}

	public List<Manga> findCollection(String username, String query, Long genreId, Long authorId,
			ReadingStatus status, boolean favorites, String sort) {
		return find(query, genreId, authorId, sort, null, username, status, favorites);
	}

	// Загружаем данные только выбранных рекомендаций, без отдельного запроса на каждую карточку
	public List<Manga> findByIds(List<Long> ids) {
		if (ids.isEmpty()) {
			return List.of();
		}
		return find("", null, null, "title", null, null, null, false, ids);
	}

	private List<Manga> find(String query, Long genreId, Long authorId, String sort, Long mangaId,
			String username, ReadingStatus status, boolean favorites) {
		return find(query, genreId, authorId, sort, mangaId, username, status, favorites, null);
	}

	private List<Manga> find(String query, Long genreId, Long authorId, String sort, Long mangaId,
			String username, ReadingStatus status, boolean favorites, List<Long> ids) {
		// Приводим русские буквы к одному регистру через translate даже при локали базы C
		// Через strpos ищем подстроку, включая обычные символы % и _
		String sql = """
				SELECT m.*, r.average_rating, COALESCE(r.rating_count, 0) AS rating_count, a.id AS author_id, a.name AS author_name, g.id AS genre_id, g.name AS genre_name
				FROM manga m
""" + RATING_JOIN + """
				LEFT JOIN manga_authors ma ON ma.manga_id = m.id
				LEFT JOIN authors a ON a.id = ma.author_id
				LEFT JOIN manga_genres mg ON mg.manga_id = m.id
				LEFT JOIN genres g ON g.id = mg.genre_id
				WHERE strpos(
				    translate(lower(m.title), 'АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ', 'абвгдеёжзийклмнопрстуфхцчшщъыьэюя'),
				    translate(lower(?), 'АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ', 'абвгдеёжзийклмнопрстуфхцчшщъыьэюя')
				) > 0
				""";
		// Значения для знаков ? кладём в список в том же порядке, в каком добавляем условия в SQL
		// Передаём ввод отдельно от SQL, чтобы введённая строка не могла изменить команды запроса
		List<Object> parameters = new ArrayList<>();
		parameters.add(query);

		// Число мест для параметров определяем по списку, сами номера передаём отдельно
		if (ids != null) {
			sql += " AND m.id IN (" + String.join(",", java.util.Collections.nCopies(ids.size(), "?")) + ")";
			parameters.addAll(ids);
		}
		// Фильтр выбирает произведение целиком, поэтому в ответ попадут все его авторы и жанры
		if (genreId != null) {
			sql += " AND m.id IN (SELECT manga_id FROM manga_genres WHERE genre_id = ?)";
			parameters.add(genreId);
		}
		// Для выбранного автора добавляем условие вместе с уже заданными поиском и жанром
		if (authorId != null) {
			sql += " AND m.id IN (SELECT manga_id FROM manga_authors WHERE author_id = ?)";
			parameters.add(authorId);
		}
		// Для отдельной карточки ограничиваем результат одним id
		if (mangaId != null) {
			sql += " AND m.id = ?";
			parameters.add(mangaId);
		}
		// Подзапрос выбирает только личные записи и не размножает строки авторов и жанров
		if (username != null) {
			sql += " AND EXISTS (SELECT 1 FROM user_collection c JOIN users u ON u.id = c.user_id"
					+ " WHERE c.manga_id = m.id AND u.username = ?";
			parameters.add(username);
			if (status != null) {
				sql += " AND c.reading_status = ?";
				parameters.add(status.name());
			}
			if (favorites) {
				sql += " AND c.favorite = true";
			}
			sql += ")";
		}
		// Выбираем готовый ORDER BY по режиму сортировки, чтобы исключить произвольный текст в SQL
		sql += switch (sort) {
			case "title_desc" -> " ORDER BY m.title DESC, m.id, a.name, g.name";
			case "year" -> " ORDER BY m.release_year DESC, m.title, m.id, a.name, g.name";
			case "year_asc" -> " ORDER BY m.release_year ASC, m.title, m.id, a.name, g.name";
			// Мангу без оценок помещаем в конец при обоих направлениях сортировки
			case "rating" -> " ORDER BY r.average_rating DESC NULLS LAST, m.title, m.id, a.name, g.name";
			case "rating_asc" -> " ORDER BY r.average_rating ASC NULLS LAST, m.title, m.id, a.name, g.name";
			case "title" -> " ORDER BY m.title, m.id, a.name, g.name";
			default -> throw new IllegalArgumentException("Неизвестная сортировка");
		};

		return jdbc.query(sql, rows -> {
			// Собираем строки по id манги, а через LinkedHashMap сохраняем порядок SQL-результата
			Map<Long, Manga> catalog = new LinkedHashMap<>();
			// Обходим строки SQL-результата, в котором одно произведение может повторяться из-за связей
			while (rows.next()) {
				long id = rows.getLong("id");
				Manga manga = catalog.get(id);
				// Создаём карточку при первом появлении id, затем дополняем её списки связей
				if (manga == null) {
					manga = new Manga(id, rows.getString("title"), rows.getString("description"),
							rows.getInt("release_year"), rows.getString("status"),
							new ArrayList<>(), new ArrayList<>(), rows.getBigDecimal("average_rating"), rows.getLong("rating_count"));
					catalog.put(id, manga);
				}
				// Если у манги два жанра, SQL вернёт одного автора дважды. В карточку добавляем его один раз
				if (rows.getObject("author_id") != null) {
					Author author = new Author(rows.getLong("author_id"), rows.getString("author_name"));
					if (!manga.authors().contains(author)) {
						manga.authors().add(author);
					}
				}
				// Добавляем каждый жанр один раз, даже если JOIN повторил его для разных авторов
				if (rows.getObject("genre_id") != null) {
					Genre genre = new Genre(rows.getLong("genre_id"), rows.getString("genre_name"));
					if (!manga.genres().contains(genre)) {
						manga.genres().add(genre);
					}
				}
			}
			// Возвращаем собранные карточки в порядке, который задала сортировка SQL
			return new ArrayList<>(catalog.values());
		}, parameters.toArray());
	}
	// Все записи и связи вызываем из одной транзакции сервиса
	public long add(String title, String description, int year, String status) {
		return jdbc.queryForObject("INSERT INTO manga(title,description,release_year,status) VALUES (?,?,?,?) RETURNING id",
				Long.class, title.strip(), description, year, status);
	}

	public boolean update(long id, String title, String description, int year, String status) {
		return jdbc.update("UPDATE manga SET title=?, description=?, release_year=?, status=? WHERE id=?",
				title.strip(), description, year, status, id) == 1;
	}

	// После проверки формы заменяем связи целиком, не создавая повторяющихся пар
	public void replaceLinks(long id, List<Long> authorIds, List<Long> genreIds) {
		jdbc.update("DELETE FROM manga_authors WHERE manga_id=?", id);
		jdbc.update("DELETE FROM manga_genres WHERE manga_id=?", id);
		for (Long author : new java.util.LinkedHashSet<>(authorIds)) {
			jdbc.update("INSERT INTO manga_authors VALUES (?,?)", id, author);
		}
		for (Long genre : new java.util.LinkedHashSet<>(genreIds)) {
			jdbc.update("INSERT INTO manga_genres VALUES (?,?)", id, genre);
		}
	}

	// Коллекции, оценки и связи удаляются существующими внешними ключами CASCADE
	public boolean remove(long id) {
		return jdbc.update("DELETE FROM manga WHERE id=?", id) == 1;
	}

}
