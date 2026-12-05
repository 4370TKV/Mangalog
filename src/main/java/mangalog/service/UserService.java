package mangalog.service;

import mangalog.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

// Проверки логина и пароля при регистрации пользователя
@Service
public class UserService {

	private final UserRepository userRepository;
	// Общий PasswordEncoder с BCrypt получаем из SecurityConfig
	private final PasswordEncoder passwordEncoder;

	public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
	}

	// Проверяем данные, сохраняем пользователя и возвращаем результат регистрации
	public RegistrationResult register(String username, String password) {
		// Проверяем длину логина от 3 до 32 символов и допустимые латинские буквы, цифры и _
		if (username == null || !username.matches("[A-Za-z0-9_]{3,32}")) {
			return RegistrationResult.INVALID_USERNAME;
		}

		// Проверяем минимум 8 кодовых точек Unicode, учитывая обычный эмодзи как одну кодовую точку
		if (password == null || password.codePointCount(0, password.length()) < 8) {
			return RegistrationResult.PASSWORD_TOO_SHORT;
		}

		// Проверяем предел BCrypt в 72 байта до вызова хеширования
		// Считаем байты UTF-8, где латинская буква из ASCII занимает 1 байт, русская буква занимает 2
		if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
			return RegistrationResult.PASSWORD_TOO_LONG;
		}

		// Создаём хеш BCrypt и передаём его в репозиторий для сохранения
		String passwordHash = passwordEncoder.encode(password);
		// PostgreSQL сообщает, была ли добавлена строка с этим логином
		if (!userRepository.save(username, passwordHash)) {
			return RegistrationResult.TAKEN;
		}

		return RegistrationResult.OK;
	}

}
