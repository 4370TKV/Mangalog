package mangalog.service;

import mangalog.model.User;
import mangalog.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

// Получение пользователя из таблицы users для проверки входа в Spring Security
// Передаём сохранённый хеш, с которым Spring Security проверит введённый пароль
@Service
public class DbUserDetailsService implements UserDetailsService {

	private final UserRepository userRepository;

	public DbUserDetailsService(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	// Spring Security вызывает этот метод при обработке формы входа
	@Override
	public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
		User user = userRepository.findByUsername(username);

		// Сообщаем об отсутствии пользователя, чтобы Spring Security отклонил вход
		if (user == null) {
			throw new UsernameNotFoundException("Пользователь не найден: " + username);
		}

		// Указываем полное имя класса User из Spring Security, чтобы различать два класса User
		// Заполняем данные для проверки входа логином и сохранённым хешем
		return org.springframework.security.core.userdetails.User
				.withUsername(user.getUsername())
				.password(user.getPasswordHash())
				.roles(user.getRole().equals("ADMIN") ? new String[]{"ADMIN", "READER"} : new String[]{"READER"})
				.build();
	}

}
