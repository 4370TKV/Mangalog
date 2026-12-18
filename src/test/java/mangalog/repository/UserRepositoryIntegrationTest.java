package mangalog.repository;

import mangalog.model.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// JUnit запускает этот класс только с отдельной локальной базой mangalog_test
@EnabledIfEnvironmentVariable(named = "DB_URL",
		matches = "jdbc:postgresql://(?:localhost|127\\.0\\.0\\.1):[0-9]+/mangalog_test")
@SpringBootTest
class UserRepositoryIntegrationTest {

	private final String username = "qa_" + UUID.randomUUID().toString().substring(0, 24).replace("-", "");

	@Autowired
	private UserRepository repository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder encoder;

	// Повторная вставка не меняет хеш первого пользователя
	@Test
	void savesHashAndKeepsExistingUserOnConflict() {
		String hash = encoder.encode("password");
		long countBefore = repository.count();
		try {
			boolean firstSaved = repository.save(username, hash);
			String otherHash = encoder.encode("another-password");
			boolean duplicateSaved = repository.save(username, otherHash);

			assertTrue(firstSaved);
			assertFalse(duplicateSaved);
			assertEquals(countBefore + 1, repository.count());

			User user = repository.findByUsername(username);
			assertNotNull(user);
			assertEquals(hash, user.getPasswordHash());
			assertTrue(encoder.matches("password", user.getPasswordHash()));
		} finally {
			deleteTestUser();
		}
	}

	// Из двух попыток записать один логин PostgreSQL принимает только одну
	@Test
	void onlyOneConcurrentInsertSucceeds() throws Exception {
		String hash = encoder.encode("password");
		CountDownLatch start = new CountDownLatch(1);

		// Оба потока выполняют одну и ту же задачу с одинаковым логином
		Callable<Boolean> insert = () -> {
			start.await();
			return repository.save(username, hash);
		};

		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			Future<Boolean> first = executor.submit(insert);
			Future<Boolean> second = executor.submit(insert);
			// Этот сигнал разрешает обе попытки вставки. Какой поток первым запишет логин, для теста неважно
			start.countDown();

			boolean firstSaved = first.get(10, TimeUnit.SECONDS);
			boolean secondSaved = second.get(10, TimeUnit.SECONDS);
			assertTrue(firstSaved != secondSaved, "Один INSERT должен пройти, второй — вернуть false");
		} finally {
			deleteTestUser();
		}
	}

	// После проверки тест удаляет только свою запись
	private void deleteTestUser() {
		jdbcTemplate.update("DELETE FROM users WHERE username = ?", username);
	}
}
