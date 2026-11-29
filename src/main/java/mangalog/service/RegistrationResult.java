package mangalog.service;

// результат регистрации
public enum RegistrationResult {
	OK,
	TAKEN,
	INVALID_USERNAME,
	PASSWORD_TOO_SHORT,
	PASSWORD_TOO_LONG
}
