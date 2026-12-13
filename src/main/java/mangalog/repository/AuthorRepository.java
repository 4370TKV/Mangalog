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

	// Уникальность имени и запрет удаления используемой записи проверяет PostgreSQL
	public long add(String name) {
		return jdbc.queryForObject("INSERT INTO authors(name) VALUES (?) RETURNING id", Long.class, name.strip());
	}

	public boolean rename(long id, String name) {
		return jdbc.update("UPDATE authors SET name = ? WHERE id = ?", name.strip(), id) == 1;
	}

	public boolean remove(long id) {
		return jdbc.update("DELETE FROM authors WHERE id = ?", id) == 1;
	}

}
