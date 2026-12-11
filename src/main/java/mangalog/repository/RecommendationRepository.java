package mangalog.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.LinkedHashMap;
import java.util.Map;

@Repository
public class RecommendationRepository {
	private final JdbcTemplate jdbc;

	public RecommendationRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	// Статус чтения не учитываем, вес равен числу любимых произведений с жанром
	private static final String WEIGHTS = """
			SELECT mg.genre_id, COUNT(*) AS weight
			FROM user_collection c JOIN users u ON u.id = c.user_id
			JOIN manga_genres mg ON mg.manga_id = c.manga_id
			WHERE u.username = ? AND c.favorite = true
			GROUP BY mg.genre_id
			""";

	// Возвращаем веса по номерам жанров для пояснения результата
	public Map<Long, Long> weights(String username) {
		return jdbc.query(WEIGHTS, rows -> {
			Map<Long, Long> result = new LinkedHashMap<>();
			while (rows.next()) {
				result.put(rows.getLong("genre_id"), rows.getLong("weight"));
			}
			return result;
		}, username);
	}

	// Исключаем всю коллекцию и ограничиваем результат до загрузки авторов и жанров
	public Map<Long, Long> candidates(String username) {
		return candidates(username, "", null, null, "weight");
	}

	// Применяем поиск и фильтры до ограничения десятью результатами
	public Map<Long, Long> candidates(String username, String q, Long genreId, Long authorId, String sort) {
		return candidates(username, q, genreId, authorId, "", sort);
	}

	public Map<Long, Long> candidates(String username, String q, Long genreId, Long authorId, String status, String sort) {
		String sql = "WITH weights AS (" + WEIGHTS + """
			), candidates AS (
			    SELECT mg.manga_id, SUM(w.weight) AS weight
			    FROM manga_genres mg JOIN weights w ON w.genre_id = mg.genre_id
			    WHERE NOT EXISTS (
			        SELECT 1 FROM user_collection c JOIN users u ON u.id = c.user_id
			        WHERE u.username = ? AND c.manga_id = mg.manga_id
			    )
			    GROUP BY mg.manga_id
			)
			SELECT m.id, c.weight FROM candidates c JOIN manga m ON m.id = c.manga_id
			""" + MangaRepository.RATING_JOIN + """
			WHERE strpos(
			    translate(lower(m.title), 'АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ', 'абвгдеёжзийклмнопрстуфхцчшщъыьэюя'),
			    translate(lower(?), 'АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ', 'абвгдеёжзийклмнопрстуфхцчшщъыьэюя')
			) > 0
			""";
		java.util.List<Object> parameters = new java.util.ArrayList<>();
		parameters.add(username);
		parameters.add(username);
		parameters.add(q);
		if (genreId != null) {
			sql += " AND EXISTS (SELECT 1 FROM manga_genres mg WHERE mg.manga_id = m.id AND mg.genre_id = ?)";
			parameters.add(genreId);
		}
		if (authorId != null) {
			sql += " AND EXISTS (SELECT 1 FROM manga_authors ma WHERE ma.manga_id = m.id AND ma.author_id = ?)";
			parameters.add(authorId);
		}
		if (!status.isBlank()) {
			sql += " AND m.status = ?";
			parameters.add(status);
		}
		sql += switch (sort) {
			case "weight" -> " ORDER BY c.weight DESC, r.average_rating DESC NULLS LAST, m.id";
			case "title" -> " ORDER BY m.title, m.id";
			case "title_desc" -> " ORDER BY m.title DESC, m.id";
			case "year" -> " ORDER BY m.release_year DESC, m.title, m.id";
			case "year_asc" -> " ORDER BY m.release_year ASC, m.title, m.id";
			case "rating" -> " ORDER BY r.average_rating DESC NULLS LAST, c.weight DESC, m.id";
			case "rating_asc" -> " ORDER BY r.average_rating ASC NULLS LAST, c.weight DESC, m.id";
			default -> throw new IllegalArgumentException("Неизвестная сортировка");
		};
		sql += " LIMIT 10";
		return jdbc.query(sql, rows -> {
			Map<Long, Long> result = new LinkedHashMap<>();
			while (rows.next()) {
				result.put(rows.getLong("id"), rows.getLong("weight"));
			}
			return result;
		}, parameters.toArray());
	}
}
