package mangalog.service;

import java.nio.charset.StandardCharsets;

// Общие правила регистрации и изменения учётных данных
public class UserValidation {
	// Проверяем длину и разрешённые символы логина одним выражением
	public static boolean validUsername(String username) {
		return username != null && username.matches("[A-Za-z0-9_]{3,32}");
	}

	// Считаем символы так же, как при регистрации, включая Unicode
	public static boolean passwordTooShort(String password) {
		return password == null || password.codePointCount(0, password.length()) < 8;
	}

	// Ограничение BCrypt проверяем до хеширования
	public static boolean passwordTooLong(String password) {
		return password != null && password.getBytes(StandardCharsets.UTF_8).length > 72;
	}
}
