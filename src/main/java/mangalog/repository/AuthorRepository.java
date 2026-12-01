package mangalog.repository;

import mangalog.model.Author;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

// Чтение справочника авторов для фильтра каталога
@Repository
public class AuthorRepository {
	private final JdbcTemplate jdbc;

	public AuthorRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	// Получаем все записи справочника в порядке имени и id
	public List<Author> findAll() {
		String sql = "SELECT id, name FROM authors ORDER BY name, id";
		// Из каждой строки результата создаём объект с id и названием
		return jdbc.query(sql, (row, number) -> new Author(row.getLong("id"), row.getString("name")));
	}

}
