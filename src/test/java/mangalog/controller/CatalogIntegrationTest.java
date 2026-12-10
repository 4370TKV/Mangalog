package mangalog.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Проверяем совместную работу контроллеров, шаблонов, Spring Security и PostgreSQL
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/mangalog_test")
class CatalogIntegrationTest {
	@Autowired private MockMvc mvc;
	@Autowired private JdbcTemplate jdbc;

	// Проверяем регистрацию, вход после защищённого адреса, данные шапки и завершение сессии
	@Test
	void readerCanRegisterLoginAndReadManga() throws Exception {
		String login = "qa_" + UUID.randomUUID().toString().substring(0, 8);
		mvc.perform(post("/register").with(csrf()).param("username", login).param("password", "test-password"))
				.andExpect(redirectedUrl("/login?registered")).andExpect(unauthenticated());
		// Регистрация оставляет читателя гостем, поэтому защищённая страница направит его на вход
		MockHttpSession savedSession = (MockHttpSession) mvc.perform(get("/success"))
				.andExpect(status().is3xxRedirection()).andReturn().getRequest().getSession(false);
		assertNotNull(savedSession);
		MockHttpSession session = (MockHttpSession) mvc.perform(post("/login").session(savedSession).with(csrf())
						.param("username", login).param("password", "test-password"))
				.andExpect(redirectedUrl("/catalog")).andReturn().getRequest().getSession(false);
		assertNotNull(session);
		mvc.perform(get("/catalog").session(session))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString(login)))
				.andExpect(content().string(containsString("action=\"/logout\"")))
				.andExpect(content().string(containsString("name=\"_csrf\"")));
		mvc.perform(get("/success").session(session)).andExpect(redirectedUrl("/catalog"));
		// Проверяем ответ 404 для неизвестного маршрута
		mvc.perform(get("/authors/1").session(session)).andExpect(status().isNotFound());
		// Создаём произведение в тестовой транзакции и проверяем его чтение через JSON API
		long id = jdbc.queryForObject("INSERT INTO manga(title, release_year, status) VALUES ('Test', 2024, 'Выходит') RETURNING id", Long.class);
		mvc.perform(get("/api/manga/" + id).session(session))
				.andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id))
				.andExpect(jsonPath("$.title").value("Test"));
		// Spring Security принимает выход с CSRF и завершает сессию
		mvc.perform(post("/logout").session(session)).andExpect(status().isForbidden());
		mvc.perform(post("/logout").session(session).with(csrf()))
				.andExpect(redirectedUrl("/catalog"));
		// Проверяем, что после выхода прежняя сессия завершена
		assertTrue(session.isInvalid());
		mvc.perform(get("/catalog"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Гость")))
				.andExpect(content().string(not(containsString("action=\"/logout\""))));
	}

	// Гость попадает в каталог с корня сайта и может отдельно открыть диагностику
	@Test
	void guestCanOpenCatalogAndDiagnostics() throws Exception {
		mvc.perform(get("/")).andExpect(redirectedUrl("/catalog"));
		mvc.perform(get("/catalog")).andExpect(status().isOk()).andExpect(view().name("catalog"));
		mvc.perform(get("/db-check")).andExpect(status().isOk())
				.andExpect(view().name("index")).andExpect(model().attributeExists("userCount"));
		// Файла пока нет, но запрос ресурса должен дойти до обработчика, а не до формы входа
		mvc.perform(get("/css/missing.css")).andExpect(status().isNotFound());
	}

	@Test
	void filtersCatalogByReleaseStatus() throws Exception {
		String suffix = UUID.randomUUID().toString().substring(0, 8);
		jdbc.update("INSERT INTO manga(title, release_year, status) VALUES (?, 2024, 'Выходит'), (?, 2024, 'Завершена')",
				"status_running_" + suffix, "status_done_" + suffix);
		mvc.perform(get("/catalog").param("q", suffix).param("status", "Завершена"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("status_done_" + suffix)))
				.andExpect(content().string(not(containsString("status_running_" + suffix))));
	}

	// Проверяем имя автора в карточке и выбор произведения через фильтр каталога
	@Test
	void mangaKeepsAuthorWithoutAuthorPageLink() throws Exception {
		long manga = jdbc.queryForObject("INSERT INTO manga(title, release_year, status) VALUES ('Card test', 2024, 'Выходит') RETURNING id", Long.class);
		// Создаём автора с уникальным именем и связываем его с тестовой мангой
		long author = jdbc.queryForObject("INSERT INTO authors(name) VALUES (?) RETURNING id", Long.class, "Автор " + UUID.randomUUID());
		jdbc.update("INSERT INTO manga_authors VALUES (?, ?)", manga, author);
		mvc.perform(get("/catalog/" + manga)).andExpect(status().isOk())
				.andExpect(content().string(containsString("Автор ")))
				.andExpect(content().string(not(containsString("/authors/"))));
		mvc.perform(get("/catalog").param("authorId", String.valueOf(author)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Card test")))
				.andExpect(content().string(not(containsString("/authors/"))));
	}

	// Проверяем переход на форму с сообщением при неверных данных входа
	@Test
	void loginErrorStillVisible() throws Exception {
		mvc.perform(post("/login").with(csrf()).param("username", "missing_" + UUID.randomUUID())
						.param("password", "wrong"))
				.andExpect(redirectedUrl("/login?error"));
		mvc.perform(get("/login?error")).andExpect(status().isOk())
				.andExpect(content().string(containsString("Неверный логин или пароль")));
	}
}
