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

	// При повторной отправке заменяем число в существующей записи только для манги из коллекции
	public boolean save(String username, long mangaId, int score) {
		String sql = """
				INSERT INTO manga_ratings(user_id, manga_id, score)
				SELECT u.id, c.manga_id, ? FROM users u
				JOIN user_collection c ON c.user_id = u.id
				WHERE u.username = ? AND c.manga_id = ?
				ON CONFLICT (user_id, manga_id) DO UPDATE SET score = EXCLUDED.score
				""";
		if (jdbc.update(sql, score, username, mangaId) == 1) {
			return true;
		}
		Boolean exists = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM manga WHERE id = ?)", Boolean.class, mangaId);
		if (Boolean.TRUE.equals(exists)) {
			throw new IllegalStateException("Для оценки манги добавьте её в коллекцию");
		}
		return false;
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
