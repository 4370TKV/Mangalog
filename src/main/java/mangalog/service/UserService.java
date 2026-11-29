package mangalog.service;

import mangalog.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

// Бизнес-логика пользователей. Пока тут только регистрация
@Service
public class UserService {

	private final UserRepository userRepository;
	// BCrypt создаёт хеш пароля
	private final PasswordEncoder passwordEncoder;

	public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
	}

	// Регистрация нового пользователя и вывод того, чем всё закончилось
	public RegistrationResult register(String username, String password) {
		// весь логин должен состоять из 3–32 латинских букв, цифр или знаков _
		if (username == null || !username.matches("[A-Za-z0-9_]{3,32}")) {
			return RegistrationResult.INVALID_USERNAME;
		}

		// Java считает эмодзи за один символ при подсчёте кодовых точек
		if (password == null || password.codePointCount(0, password.length()) < 8) {
			return RegistrationResult.PASSWORD_TOO_SHORT;
		}

		// BCrypt не принимает пароль длиннее 72 байт, иначе будет ошибка 500
		// байты считаем в UTF-8: латинская буква = 1 байт, русская = 2
		if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
			return RegistrationResult.PASSWORD_TOO_LONG;
		}

		// в базу кладём не пароль, а его хеш
		String passwordHash = passwordEncoder.encode(password);
		// PostgreSQL сообщает, была ли добавлена строка с этим логином
		if (!userRepository.save(username, passwordHash)) {
			return RegistrationResult.TAKEN;
		}

		return RegistrationResult.OK;
	}

}
