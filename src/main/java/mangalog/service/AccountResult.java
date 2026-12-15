package mangalog.service;

// Результат изменения аккаунта с сообщением для формы
public enum AccountResult {
	OK("Изменения сохранены"),
	TAKEN("Такой логин уже занят"),
	INVALID_USERNAME("Логин должен содержать от 3 до 32 латинских букв, цифр или символов _"),
	WRONG_PASSWORD("Неверный текущий пароль"),
	PASSWORD_TOO_SHORT("Пароль должен содержать от 8 до 18 символов"),
	PASSWORD_TOO_LONG("Пароль должен содержать от 8 до 18 символов");

	private final String message;

	AccountResult(String message) {
		this.message = message;
	}

	public String getMessage() {
		return message;
	}
}
