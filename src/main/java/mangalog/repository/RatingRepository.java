package mangalog.repository;

import mangalog.model.Rating;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RatingRepository {
	private final JdbcTemplate jdbc;

	public RatingRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	// При повторной отправке заменяем число в существующей записи
	public boolean save(String username, long mangaId, int score) {
		String sql = """
				INSERT INTO manga_ratings(user_id, manga_id, score)
				SELECT u.id, m.id, ? FROM users u CROSS JOIN manga m
				WHERE u.username = ? AND m.id = ?
				ON CONFLICT (user_id, manga_id) DO UPDATE SET score = EXCLUDED.score
				""";
		return jdbc.update(sql, score, username, mangaId) == 1;
	}

	// Возвращаем личную оценку или null, если читатель ещё не оценивал мангу
	public Rating find(String username, long mangaId) {
		String sql = """
				SELECT r.manga_id, r.score FROM manga_ratings r
				JOIN users u ON u.id = r.user_id WHERE u.username = ? AND r.manga_id = ?
				""";
		var ratings = jdbc.query(sql, (rs, rowNum) -> new Rating(rs.getLong("manga_id"), rs.getInt("score")), username, mangaId);
		return ratings.isEmpty() ? null : ratings.get(0);
	}

	// Удаляем запись только того пользователя, который выполнил вход
	public void remove(String username, long mangaId) {
		jdbc.update("DELETE FROM manga_ratings WHERE user_id = (SELECT id FROM users WHERE username = ?) AND manga_id = ?",
				username, mangaId);
	}
}
