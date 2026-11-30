package mangalog.repository;

import mangalog.model.Author;
import mangalog.model.Genre;
import mangalog.model.Manga;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Репозиторий читает каталог и карточку одним запросом к PostgreSQL
@Repository
public class MangaRepository {
	private final JdbcTemplate jdbc;

	public MangaRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public List<Manga> find(String query, Long genreId, Long authorId, String sort, Long mangaId) {
		// Явное преобразование кириллицы сохраняет поиск без учёта регистра даже при локали C.
		// strpos ищет буквальную подстроку: знаки % и _ не становятся шаблонами поиска.
		String sql = """
				SELECT m.*, a.id AS author_id, a.name AS author_name, g.id AS genre_id, g.name AS genre_name
				FROM manga m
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
		List<Object> parameters = new ArrayList<>();
		parameters.add(query);

		// Фильтр выбирает произведение целиком, поэтому в ответ попадут все его авторы и жанры
		if (genreId != null) {
			sql += " AND m.id IN (SELECT manga_id FROM manga_genres WHERE genre_id = ?)";
			parameters.add(genreId);
		}
		if (authorId != null) {
			sql += " AND m.id IN (SELECT manga_id FROM manga_authors WHERE author_id = ?)";
			parameters.add(authorId);
		}
		if (mangaId != null) {
			sql += " AND m.id = ?";
			parameters.add(mangaId);
		}
		// Направления берём только из фиксированного списка, пользовательский текст в SQL не вставляется.
		sql += switch (sort) {
			case "title_desc" -> " ORDER BY m.title DESC, m.id, a.name, g.name";
			case "year" -> " ORDER BY m.release_year DESC, m.title, m.id, a.name, g.name";
			case "year_asc" -> " ORDER BY m.release_year ASC, m.title, m.id, a.name, g.name";
			// Пока оценок нет, оба направления рейтинга используют одинаковый порядок по названию.
			case "title", "rating", "rating_asc" -> " ORDER BY m.title, m.id, a.name, g.name";
			default -> throw new IllegalArgumentException("Неизвестная сортировка");
		};

		return jdbc.query(sql, rows -> {
			// По id находим уже начатую карточку, а LinkedHashMap сохраняет порядок из SQL
			Map<Long, Manga> catalog = new LinkedHashMap<>();
			while (rows.next()) {
				long id = rows.getLong("id");
				Manga manga = catalog.get(id);
				if (manga == null) {
					manga = new Manga(id, rows.getString("title"), rows.getString("description"),
							rows.getInt("release_year"), rows.getString("status"),
							new ArrayList<>(), new ArrayList<>(), null, 0);
					catalog.put(id, manga);
				}
				// Если у манги два жанра, SQL вернёт одного автора дважды. В карточку добавляем его один раз
				if (rows.getObject("author_id") != null) {
					Author author = new Author(rows.getLong("author_id"), rows.getString("author_name"));
					if (!manga.authors().contains(author)) {
						manga.authors().add(author);
					}
				}
				if (rows.getObject("genre_id") != null) {
					Genre genre = new Genre(rows.getLong("genre_id"), rows.getString("genre_name"));
					if (!manga.genres().contains(genre)) {
						manga.genres().add(genre);
					}
				}
			}
			return new ArrayList<>(catalog.values());
		}, parameters.toArray());
	}
}
