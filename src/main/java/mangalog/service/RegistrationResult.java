package mangalog.service;

// Результат регистрации для выбора перехода в контроллере
public enum RegistrationResult {
	OK,       // Пользователь создан
	TAKEN,    // Логин занят
	INVALID   // Логин или пароль не прошёл проверки
}
