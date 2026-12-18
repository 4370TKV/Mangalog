package mangalog.repository;

import mangalog.model.CollectionEntry;
import mangalog.model.ReadingStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.List;

// Все запросы ограничиваем логином из текущей авторизации
@Repository
public class CollectionRepository {
	private final JdbcTemplate jdbc;

	public CollectionRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	// Получаем личные статусы отдельно от общих сведений о произведениях
	public List<CollectionEntry> findAll(String username) {
		String sql = """
				SELECT c.manga_id, c.reading_status, c.favorite
				FROM user_collection c JOIN users u ON u.id = c.user_id
				WHERE u.username = ? ORDER BY c.manga_id
				""";
		return jdbc.query(sql, (row, number) -> new CollectionEntry(row.getLong("manga_id"),
				ReadingStatus.valueOf(row.getString("reading_status")), row.getBoolean("favorite")), username);
	}

	// Добавляем произведение или заменяем статус в существующей записи
	public boolean setStatus(String username, long mangaId, ReadingStatus status) {
		String sql = """
				INSERT INTO user_collection (user_id, manga_id, reading_status)
				SELECT u.id, m.id, ? FROM users u CROSS JOIN manga m
				WHERE u.username = ? AND m.id = ?
				ON CONFLICT (user_id, manga_id)
				DO UPDATE SET reading_status = EXCLUDED.reading_status
				""";
		// Меняем только статус, чтобы не потерять любимое при повторной отправке формы
		return jdbc.update(sql, status.name(), username, mangaId) == 1;
	}

	// Изменяем любимое только у произведения из собственной коллекции
	public boolean setFavorite(String username, long mangaId, boolean favorite) {
		String sql = """
				UPDATE user_collection SET favorite = ?
				WHERE manga_id = ? AND user_id = (SELECT id FROM users WHERE username = ?)
				""";
		return jdbc.update(sql, favorite, mangaId, username) == 1;
	}

	// Удаляем запись только из коллекции текущего пользователя
	public void remove(String username, long mangaId) {
		String sql = """
				DELETE FROM user_collection
				WHERE manga_id = ? AND user_id = (SELECT id FROM users WHERE username = ?)
				""";
		jdbc.update(sql, mangaId, username);
	}
}
