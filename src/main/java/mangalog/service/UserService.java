package mangalog.service;

import mangalog.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;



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
		if (!UserValidation.validUsername(username)) {
			return RegistrationResult.INVALID_USERNAME;
		}

		// Проверяем минимальную длину пароля в символах Unicode
		if (UserValidation.passwordTooShort(password)) {
			return RegistrationResult.PASSWORD_TOO_SHORT;
		}

		// Проверяем максимум 18 символов до хеширования
		if (UserValidation.passwordTooLong(password)) {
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
