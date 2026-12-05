package mangalog.service;

import mangalog.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class UserServiceTest {

	private UserRepository repository;
	private PasswordEncoder encoder;
	private UserService service;

	// Перед каждым тестом Mockito создаёт заглушки вместо базы и BCrypt
	@BeforeEach
	void setUp() {
		repository = mock(UserRepository.class);
		encoder = mock(PasswordEncoder.class);
		service = new UserService(repository, encoder);
	}

	@Test
	void rejectsTwoCharacterUsername() {
		// Минимальная длина логина — три символа, поэтому сервис должен сразу вернуть ошибку
		RegistrationResult result = service.register("ab", "password");

		assertEquals(RegistrationResult.INVALID_USERNAME, result);
		verifyNoInteractions(repository, encoder);
	}

	@Test
	void rejects33CharacterUsername() {
		RegistrationResult result = service.register("a".repeat(33), "password");

		assertEquals(RegistrationResult.INVALID_USERNAME, result);
		verifyNoInteractions(repository, encoder);
	}

	@Test
	void rejectsEmptyUsername() {
		RegistrationResult result = service.register("", "password");

		assertEquals(RegistrationResult.INVALID_USERNAME, result);
		verifyNoInteractions(repository, encoder);
	}

	@Test
	void rejectsCyrillicUsername() {
		RegistrationResult result = service.register("тима", "password");

		assertEquals(RegistrationResult.INVALID_USERNAME, result);
		verifyNoInteractions(repository, encoder);
	}

	@Test
	void rejectsSpaceInUsername() {
		RegistrationResult result = service.register("user name", "password");

		assertEquals(RegistrationResult.INVALID_USERNAME, result);
		verifyNoInteractions(repository, encoder);
	}

	@Test
	void rejectsHyphenInUsername() {
		RegistrationResult result = service.register("user-name", "password");

		assertEquals(RegistrationResult.INVALID_USERNAME, result);
		verifyNoInteractions(repository, encoder);
	}

	@Test
	void acceptsThreeCharacterUsername() {
		checkRegistration("abc");
	}

	@Test
	void accepts32CharacterUsername() {
		checkRegistration("a".repeat(32));
	}

	@Test
	void acceptsUsernameWithUnderscoreAndDigits() {
		checkRegistration("User_2026");
	}

	// Сервис принимает пароль из восьми символов и передаёт в репозиторий его хеш
	private void checkRegistration(String username) {
		when(encoder.encode("password")).thenReturn("test-hash");
		when(repository.save(username, "test-hash")).thenReturn(true);

		RegistrationResult result = service.register(username, "password");

		assertEquals(RegistrationResult.OK, result);
		verify(encoder).encode("password");
		verify(repository).save(username, "test-hash");
	}

	// Сервис отклоняет пароль из семи символов до обращения к базе
	@Test
	void sevenCharacterPassword() {
		RegistrationResult result = service.register("reader", "1234567");

		assertEquals(RegistrationResult.PASSWORD_TOO_SHORT, result);
		verifyNoInteractions(repository, encoder);
	}

	// Тридцать шесть букв «я» занимают ровно 72 байта и проходят проверку длины
	@Test
	void bcryptAcceptsExactly72Bytes() {
		String password = "я".repeat(36);
		when(encoder.encode(password)).thenReturn("test-hash");
		when(repository.save("reader", "test-hash")).thenReturn(true);

		RegistrationResult result = service.register("reader", password);

		assertEquals(RegistrationResult.OK, result);
	}

	// Сервис отклоняет пароль длиннее 72 байт до вызова BCrypt
	@Test
	void rejectsPasswordOver72Bytes() {
		RegistrationResult result = service.register("reader", "я".repeat(37));

		assertEquals(RegistrationResult.PASSWORD_TOO_LONG, result);
		verifyNoInteractions(repository, encoder);
	}

	// Если репозиторий не добавил строку, сервис сообщает, что логин занят
	@Test
	void usernameAlreadyTaken() {
		when(encoder.encode("password")).thenReturn("test-hash");
		when(repository.save("reader", "test-hash")).thenReturn(false);

		RegistrationResult result = service.register("reader", "password");

		assertEquals(RegistrationResult.TAKEN, result);
	}
}
