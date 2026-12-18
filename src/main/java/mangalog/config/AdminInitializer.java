package mangalog.config;

import mangalog.repository.UserRepository;
import mangalog.service.UserValidation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

// Администратора создаём при развёртывании, пароль не храним в настройках проекта
@Component
public class AdminInitializer implements ApplicationRunner {
	private final UserRepository users;
	private final PasswordEncoder encoder;
	private final String username;
	private final String password;

	public AdminInitializer(UserRepository users, PasswordEncoder encoder,
			@Value("${ADMIN_USERNAME:}") String username, @Value("${ADMIN_PASSWORD:}") String password) {
		this.users = users;
		this.encoder = encoder;
		this.username = username;
		this.password = password;
	}

	// Повторный запуск не меняет пароль администратора и не повышает роль существующего читателя
	@Override
	public void run(ApplicationArguments arguments) {
		// Если администратор уже есть, новые данные из настроек не используем
		if (users.existsAdmin()) {
			return;
		}
		if (username.isEmpty() && password.isEmpty()) {
			return;
		}
		if (!UserValidation.validUsername(username) || UserValidation.passwordTooShort(password) || UserValidation.passwordTooLong(password)) {
			throw new IllegalStateException("Проверьте ADMIN_USERNAME и ADMIN_PASSWORD: действуют правила регистрации");
		}
		var existing = users.findByUsername(username);
		if (existing == null) {
			users.createAdmin(username, encoder.encode(password));
			existing = users.findByUsername(username);
		}
		if (!existing.getRole().equals("ADMIN")) {
			throw new IllegalStateException("Логин администратора занят читателем, выберите другой ADMIN_USERNAME");
		}
	}
}
