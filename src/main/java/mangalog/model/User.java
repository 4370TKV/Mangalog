package mangalog.model;

// Пользователь из таблицы users
public class User {

	private Long id;
	private String username;
	// Храним хеш BCrypt, по которому можно проверить введённый пароль
	private String passwordHash;
	private String role;

	public User(Long id, String username, String passwordHash) {
		this(id, username, passwordHash, "READER");
	}

	public User(Long id, String username, String passwordHash, String role) {
		this.role = role;
		this.id = id;
		this.username = username;
		this.passwordHash = passwordHash;
	}

	public String getRole() {
		return role;
	}

	public Long getId() {
		return id;
	}

	public String getUsername() {
		return username;
	}

	public String getPasswordHash() {
		return passwordHash;
	}

}
