package mangalog.controller;

import mangalog.model.Manga;
import mangalog.service.MangaService;
import mangalog.service.RatingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Используем отдельную PostgreSQL и откатываем изменения после каждого теста
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/mangalog_test")
class AccountIntegrationTest {
	@Autowired private mangalog.service.AccountService accounts;
	@Autowired private mangalog.repository.UserRepository users;
	@Autowired private org.springframework.security.crypto.password.PasswordEncoder encoder;
	@Autowired private MangaService manga;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private MockMvc mvc;
	private String reader;
	private String other;
	private String prefix;
	private String password = "original123";

	// Создаём двух пользователей с настоящими хешами BCrypt
	@BeforeEach
	void prepare() {
		prefix = "account_" + UUID.randomUUID().toString().substring(0, 8);
		reader = prefix + "a";
		other = prefix + "b";
		users.save(reader, encoder.encode(password));
		users.save(other, encoder.encode(password));
	}

	// Меняется только логин, постоянный id и связи с личными данными сохраняются
	@Test
	void changesUsernameAndPreservesId() {
		long id = users.findByUsername(reader).getId();
		assertEquals(mangalog.service.AccountResult.OK, accounts.changeUsername(reader, prefix + "new"));
		assertNull(users.findByUsername(reader));
		assertEquals(id, users.findByUsername(prefix + "new").getId());
	}

	// Занятое имя не сохраняем, своё текущее имя допустимо
	@Test
	void occupiedUsernameIsRejected() {
		assertEquals(mangalog.service.AccountResult.TAKEN, accounts.changeUsername(reader, other));
		assertNotNull(users.findByUsername(reader));
		assertEquals(mangalog.service.AccountResult.OK, accounts.changeUsername(reader, reader));
	}

	// Проверяем границы и все группы запрещённых символов
	@Test
	void validatesUsername() {
		for (String invalid : new String[]{"", "ab", "a".repeat(33), "русский", "user name", "user-name", "<script>"}) {
			assertEquals(mangalog.service.AccountResult.INVALID_USERNAME, accounts.changeUsername(reader, invalid));
		}
		assertTrue(mangalog.service.UserValidation.validUsername("A_1"));
		assertTrue(mangalog.service.UserValidation.validUsername("a".repeat(32)));
		assertNotNull(users.findByUsername(reader));
	}

	// Новый пароль сохраняем только хешем, старый перестаёт подходить
	@Test
	void changesPasswordAsHash() {
		assertEquals(mangalog.service.AccountResult.OK, accounts.changePassword(reader, password, "newpass123"));
		String hash = users.findByUsername(reader).getPasswordHash();
		assertNotEquals("newpass123", hash);
		assertTrue(encoder.matches("newpass123", hash));
		assertFalse(encoder.matches(password, hash));
	}

	// При неверном текущем пароле сообщение точно соответствует требованию
	@Test
	void wrongPasswordLeavesHashUnchanged() throws Exception {
		String hash = users.findByUsername(reader).getPasswordHash();
		mvc.perform(post("/account/password").with(user(reader)).with(csrf())
				.param("currentPassword", "wrong").param("newPassword", "newpass123"))
				.andExpect(redirectedUrl("/catalog")).andExpect(flash().attribute("accountError", "Неверный текущий пароль"));
		assertEquals(hash, users.findByUsername(reader).getPasswordHash());
	}

	// Минимум считаем в символах, максимум в байтах UTF-8 по ограничению BCrypt
	@Test
	void validatesNewPassword() {
		for (String shortPassword : new String[]{"", "1234567", "😀".repeat(7)}) {
			assertEquals(mangalog.service.AccountResult.PASSWORD_TOO_SHORT, accounts.changePassword(reader, password, shortPassword));
		}
		assertEquals(mangalog.service.AccountResult.PASSWORD_TOO_LONG, accounts.changePassword(reader, password, "я".repeat(37)));
		assertEquals(mangalog.service.AccountResult.OK, accounts.changePassword(reader, password, "12345678"));
	}

	// Поля с чужими именем и id игнорируем, владелец определяется текущим входом
	@Test
	void cannotChangeAnotherAccount() throws Exception {
		String otherHash = users.findByUsername(other).getPasswordHash();
		mvc.perform(post("/account/password").with(user(reader)).with(csrf()).param("username", other)
				.param("userId", "" + users.findByUsername(other).getId())
				.param("currentPassword", password).param("newPassword", "newpass123"))
				.andExpect(flash().attribute("accountMessage", "Изменения сохранены"));
		assertEquals(otherHash, users.findByUsername(other).getPasswordHash());
		mvc.perform(post("/account/username").with(user(reader)).with(csrf()).param("username", other).param("newUsername", prefix + "new"))
				.andExpect(redirectedUrl("/catalog"));
		assertNotNull(users.findByUsername(other));
	}

	// Для обоих обработчиков нужны вход и корректный CSRF-токен
	@Test
	void guestAndMissingCsrfAreRejected() throws Exception {
		mvc.perform(get("/account")).andExpect(status().is3xxRedirection());
		for (String path : new String[]{"/account/username", "/account/password", "/account/update"}) {
			mvc.perform(post(path).with(csrf())).andExpect(status().is3xxRedirection());
			mvc.perform(post(path).with(user(reader))).andExpect(status().isForbidden());
		}
	}

	// Используем настоящий вход Spring Security и проверяем сессию после переименования
	@Test
	void realLoginAndSessionWorkAfterChanges() throws Exception {
		var login = mvc.perform(post("/login").with(csrf()).param("username", reader).param("password", password))
				.andExpect(redirectedUrl("/catalog")).andReturn();
		var session = (org.springframework.mock.web.MockHttpSession) login.getRequest().getSession(false);
		String renamed = prefix + "new";
		mvc.perform(post("/account/username").session(session).with(csrf()).param("newUsername", renamed))
				.andExpect(flash().attribute("accountMessage", "Изменения сохранены"));
		var context = (org.springframework.security.core.context.SecurityContext) session.getAttribute("SPRING_SECURITY_CONTEXT");
		assertEquals(renamed, context.getAuthentication().getName());
		mvc.perform(get("/collection").session(session)).andExpect(status().isOk());
		mvc.perform(post("/account/password").session(session).with(csrf()).param("currentPassword", password).param("newPassword", "newpass123"))
				.andExpect(flash().attribute("accountMessage", "Изменения сохранены"));
		mvc.perform(post("/login").with(csrf()).param("username", renamed).param("password", "newpass123"))
				.andExpect(redirectedUrl("/catalog"));
		mvc.perform(post("/login").with(csrf()).param("username", reader).param("password", password))
				.andExpect(redirectedUrl("/login?error"));
		mvc.perform(post("/login").with(csrf()).param("username", renamed).param("password", password))
				.andExpect(redirectedUrl("/login?error"));
	}
	// При смене имени другой вход больше не может использовать освобождённый логин
	@Test
	void expiresOtherSessionsAfterRename() throws Exception {
		var firstLogin = mvc.perform(post("/login").with(csrf()).param("username", reader).param("password", password)).andReturn();
		var secondLogin = mvc.perform(post("/login").with(csrf()).param("username", reader).param("password", password)).andReturn();
		var firstSession = (org.springframework.mock.web.MockHttpSession) firstLogin.getRequest().getSession(false);
		var secondSession = (org.springframework.mock.web.MockHttpSession) secondLogin.getRequest().getSession(false);
		mvc.perform(post("/account/username").session(firstSession).with(csrf()).param("newUsername", prefix + "new"))
				.andExpect(redirectedUrl("/catalog"));
		mvc.perform(get("/collection").session(secondSession));
		assertTrue(secondSession.isInvalid());
		mvc.perform(get("/collection").session(firstSession)).andExpect(status().isOk());
	}

	@Test
	void combinedFormChangesOnlyRequestedFields() throws Exception {
		String oldHash = users.findByUsername(reader).getPasswordHash();
		String renamed = prefix + "new";
		mvc.perform(post("/account/update").with(user(reader)).with(csrf())
				.param("newUsername", renamed).param("newPassword", ""))
				.andExpect(redirectedUrl("/account"))
				.andExpect(flash().attribute("accountMessage", "Изменения сохранены"));
		assertEquals(oldHash, users.findByUsername(renamed).getPasswordHash());
		mvc.perform(post("/account/update").with(user(renamed)).with(csrf())
				.param("newUsername", renamed).param("currentPassword", password)
				.param("newPassword", "newpass123"))
				.andExpect(redirectedUrl("/account"))
				.andExpect(flash().attribute("accountMessage", "Изменения сохранены"));
		assertTrue(encoder.matches("newpass123", users.findByUsername(renamed).getPasswordHash()));
	}

	@Test
	void wrongCurrentPasswordKeepsBothFields() throws Exception {
		String renamed = prefix + "new";
		mvc.perform(post("/account/update").with(user(reader)).with(csrf())
				.param("newUsername", renamed).param("currentPassword", "wrong")
				.param("newPassword", "newpass123"))
				.andExpect(flash().attribute("accountError", "Неверный текущий пароль"));
		assertNull(users.findByUsername(renamed));
		assertTrue(encoder.matches(password, users.findByUsername(reader).getPasswordHash()));
	}

}
