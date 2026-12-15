package mangalog.repository;

import mangalog.model.User;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

// Репозиторий для таблицы users
// Выполняем SQL через JdbcTemplate и собираем объекты пользователей из результата
@Repository
public class UserRepository {

	// JdbcTemplate - класс из Spring, через него выполняем SQL
	private final JdbcTemplate jdbcTemplate;

	// Получаем настроенный JdbcTemplate через конструктор, который вызывает Spring
	public UserRepository(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	// Получаем количество пользователей для диагностической страницы
	public long count() {
		String sql = "SELECT COUNT(*) FROM users";

		// queryForObject выполняет запрос и возвращает одно значение (тут число)
		return jdbcTemplate.queryForObject(sql, Long.class);
	}

	// Получаем пользователя по логину, а при его отсутствии возвращаем null
	public User findByUsername(String username) {
		String sql = "SELECT id, username, password_hash, role FROM users WHERE username = ?";

		// Передаём username отдельно вместо знака ?, чтобы ввод не менял структуру SQL-запроса
		// Из строки rs читаем столбцы id, username и password_hash и создаём объект User
		List<User> users = jdbcTemplate.query(sql, (rs, rowNum) -> new User(
				rs.getLong("id"),
				rs.getString("username"),
				rs.getString("password_hash"),
				rs.getString("role")
		), username);

		// Проверяем результат, в котором из-за уникальности логина может быть только одна запись
		if (users.isEmpty()) {
			return null;
		}
		return users.get(0);
	}

	// Добавляем пользователя и возвращаем false, если уникальный логин уже занят
	public boolean save(String username, String passwordHash) {
		String sql = "INSERT INTO users (username, password_hash) VALUES (?, ?) "
				+ "ON CONFLICT (username) DO NOTHING";
		return jdbcTemplate.update(sql, username, passwordHash) == 1;
	}

	// Меняем логин по постоянному id, уникальность дополнительно проверяет PostgreSQL
	public boolean changeUsername(long id, String username) {
		try {
			return jdbcTemplate.update("UPDATE users SET username = ? WHERE id = ?", username, id) == 1;
		} catch (org.springframework.dao.DuplicateKeyException exception) {
			// Одновременная регистрация с таким же логином тоже считается занятым именем
			return false;
		}
	}

	// Сохраняем новый хеш только если текущий хеш ещё не изменился другим запросом
	public boolean changePassword(long id, String oldHash, String newHash) {
		return jdbcTemplate.update("UPDATE users SET password_hash = ? WHERE id = ? AND password_hash = ?",
				newHash, id, oldHash) == 1;
	}

	// Логин и пароль меняем одним запросом, чтобы сохранить оба поля вместе
	public boolean changeCredentials(long id, String oldHash, String username, String newHash) {
		return jdbcTemplate.update("UPDATE users SET username = ?, password_hash = ? WHERE id = ? AND password_hash = ?",
				username, newHash, id, oldHash) == 1;
	}

	// Проверяем наличие любого администратора, независимо от его логина
	public boolean existsAdmin() {
		String sql = "SELECT EXISTS (SELECT 1 FROM users WHERE role = 'ADMIN')";
		return jdbcTemplate.queryForObject(sql, Boolean.class);
	}

	// Роль администратора задаётся только при развёртывании, обычная регистрация её не принимает
	public boolean createAdmin(String username, String hash) {
		return jdbcTemplate.update("INSERT INTO users(username,password_hash,role) VALUES (?,?,'ADMIN') ON CONFLICT(username) DO NOTHING",
				username, hash) == 1;
	}

}
