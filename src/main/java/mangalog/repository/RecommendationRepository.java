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
			ORDER BY c.weight DESC, r.average_rating DESC NULLS LAST, m.id
			LIMIT 10
			""";
		return jdbc.query(sql, rows -> {
			Map<Long, Long> result = new LinkedHashMap<>();
			while (rows.next()) {
				result.put(rows.getLong("id"), rows.getLong("weight"));
			}
			return result;
		}, username, username);
	}
}
