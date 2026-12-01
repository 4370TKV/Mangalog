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
		// Отклоняем пустые значения и строки из одних пробелов
		if (username.isBlank() || password.isBlank()) {
			return RegistrationResult.INVALID;
		}

		// Ограничиваем логин длиной столбца username, который имеет тип VARCHAR(50)
		if (username.length() > 50) {
			return RegistrationResult.INVALID;
		}

		// Проверяем предел BCrypt в 72 байта до вызова хеширования
		// Считаем байты UTF-8, где латинская буква из ASCII занимает 1 байт, русская буква занимает 2
		if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
			return RegistrationResult.INVALID;
		}

		// Проверяем, есть ли пользователь с таким логином
		if (userRepository.findByUsername(username) != null) {
			return RegistrationResult.TAKEN;
		}

		// Создаём хеш BCrypt и передаём его в репозиторий для сохранения
		String passwordHash = passwordEncoder.encode(password);
		userRepository.save(username, passwordHash);

		return RegistrationResult.OK;
	}

}
