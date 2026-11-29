package mangalog.repository;

import mangalog.model.Author;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

// Этот справочник нужен для фильтра каталога
@Repository
public class AuthorRepository {
	private final JdbcTemplate jdbc;

	public AuthorRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public List<Author> findAll() {
		String sql = "SELECT id, name FROM authors ORDER BY name, id";
		return jdbc.query(sql, (row, number) -> new Author(row.getLong("id"), row.getString("name")));
	}

	// Автор может быть в справочнике, даже если у него пока нет манги
	public Optional<Author> findById(long id) {
		String sql = "SELECT id, name FROM authors WHERE id = ?";
		// По одному id получим максимум одну строку. Если автора нет, findFirst вернёт пустой Optional
		return jdbc.query(sql, (row, number) -> new Author(row.getLong("id"), row.getString("name")), id)
				.stream().findFirst();
	}
}
