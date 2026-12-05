package mangalog.service;

// Результат регистрации для выбора сообщения в контроллере
public enum RegistrationResult {
	OK,
	TAKEN,
	INVALID_USERNAME,
	PASSWORD_TOO_SHORT,
	PASSWORD_TOO_LONG
}
