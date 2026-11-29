package mangalog.repository;

import mangalog.model.Author;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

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
}
