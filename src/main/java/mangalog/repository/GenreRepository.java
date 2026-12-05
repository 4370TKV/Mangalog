package mangalog.repository;

import mangalog.model.Genre;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

// Чтение справочника жанров для фильтра каталога
@Repository
public class GenreRepository {
	private final JdbcTemplate jdbc;

	public GenreRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	// Получаем все записи справочника в порядке имени и id
	public List<Genre> findAll() {
		String sql = "SELECT id, name FROM genres ORDER BY name, id";
		// Из каждой строки результата создаём объект с id и названием
		return jdbc.query(sql, (row, number) -> new Genre(row.getLong("id"), row.getString("name")));
	}
}
