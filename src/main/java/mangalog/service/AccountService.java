package mangalog.service;

import mangalog.model.User;
import mangalog.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class AccountService {
	private final UserRepository repository;
	private final PasswordEncoder encoder;

	public AccountService(UserRepository repository, PasswordEncoder encoder) {
		this.repository = repository;
		this.encoder = encoder;
	}

	// Владельца находим по текущему входу, а не по полям формы
	public AccountResult changeUsername(String currentUsername, String newUsername) {
		if (!UserValidation.validUsername(newUsername)) {
			return AccountResult.INVALID_USERNAME;
		}
		User user = currentUser(currentUsername);
		User occupied = repository.findByUsername(newUsername);
		if (occupied != null && !occupied.getId().equals(user.getId())) {
			return AccountResult.TAKEN;
		}
		return repository.changeUsername(user.getId(), newUsername) ? AccountResult.OK : AccountResult.TAKEN;
	}

	// Сначала проверяем текущий пароль, затем общий минимум и предел BCrypt
	public AccountResult changePassword(String username, String currentPassword, String newPassword) {
		User user = currentUser(username);
		if (currentPassword == null || !encoder.matches(currentPassword, user.getPasswordHash())) {
			return AccountResult.WRONG_PASSWORD;
		}
		if (UserValidation.passwordTooShort(newPassword)) {
			return AccountResult.PASSWORD_TOO_SHORT;
		}
		if (UserValidation.passwordTooLong(newPassword)) {
			return AccountResult.PASSWORD_TOO_LONG;
		}
		String hash = encoder.encode(newPassword);
		return repository.changePassword(user.getId(), user.getPasswordHash(), hash)
				? AccountResult.OK : AccountResult.WRONG_PASSWORD;
	}

	// Проверяем оба новых значения до единого обновления учётной записи
	public AccountResult changeCredentials(String currentUsername, String newUsername,
			String currentPassword, String newPassword) {
		if (!UserValidation.validUsername(newUsername)) {
			return AccountResult.INVALID_USERNAME;
		}
		User user = currentUser(currentUsername);
		User occupied = repository.findByUsername(newUsername);
		if (occupied != null && !occupied.getId().equals(user.getId())) {
			return AccountResult.TAKEN;
		}
		boolean passwordChanged = newPassword != null && !newPassword.isEmpty();
		if (passwordChanged) {
			if (currentPassword == null || !encoder.matches(currentPassword, user.getPasswordHash())) {
				return AccountResult.WRONG_PASSWORD;
			}
			if (UserValidation.passwordTooShort(newPassword)) {
				return AccountResult.PASSWORD_TOO_SHORT;
			}
			if (UserValidation.passwordTooLong(newPassword)) {
				return AccountResult.PASSWORD_TOO_LONG;
			}
		}
		if (newUsername.equals(currentUsername) && !passwordChanged) {
			return AccountResult.OK;
		}
		String hash = passwordChanged ? encoder.encode(newPassword) : user.getPasswordHash();
		try {
			return repository.changeCredentials(user.getId(), user.getPasswordHash(), newUsername, hash)
					? AccountResult.OK : AccountResult.WRONG_PASSWORD;
		} catch (org.springframework.dao.DuplicateKeyException exception) {
			return AccountResult.TAKEN;
		}
	}

	// Отсутствие пользователя означает, что текущий вход уже недействителен
	private User currentUser(String username) {
		User user = repository.findByUsername(username);
		if (user == null) {
			throw new UsernameNotFoundException("Пользователь не найден");
		}
		return user;
	}
}
