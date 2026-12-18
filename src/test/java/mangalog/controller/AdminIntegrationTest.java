package mangalog.controller;

import mangalog.service.MangaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Проверяем PostgreSQL и Security, а HTML ещё не подключён к административным маршрутам
@SpringBootTest(properties = {"spring.thymeleaf.enabled=false", "spring.mvc.view.prefix=/views/", "spring.mvc.view.suffix=.html"})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/mangalog_test")
class AdminIntegrationTest {
	@Autowired private mangalog.service.DbUserDetailsService details;
	@Autowired private mangalog.repository.UserRepository users;
	@Autowired private org.springframework.security.crypto.password.PasswordEncoder encoder;
	@Autowired private MangaService manga;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private MockMvc mvc;
	// Подменяем только отрисовку, операции и проверки доступа остаются настоящими
	@org.springframework.test.context.bean.override.mockito.MockitoBean
	private org.thymeleaf.spring6.view.ThymeleafViewResolver views;
	private String reader;
	private String prefix;
	private String password = "original123";
	private long author;
	private long genre;

	// Для каждого сценария создаём отдельные записи и удаляем их после проверки
	@BeforeEach
	void prepare() throws Exception {
		org.mockito.Mockito.when(views.resolveViewName(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any()))
				.thenAnswer(call -> {
					String name = call.getArgument(0);
					if (name.startsWith("redirect:")) return new org.springframework.web.servlet.view.RedirectView(name.substring(9));
					return new org.springframework.web.servlet.view.InternalResourceView("/views/" + name + ".html");
				});
		prefix = "admin_" + UUID.randomUUID().toString().substring(0, 8);
		reader = prefix + "reader";
		users.save(reader, encoder.encode(password));
		author = jdbc.queryForObject("INSERT INTO authors(name) VALUES (?) RETURNING id", Long.class, prefix + "author");
		genre = jdbc.queryForObject("INSERT INTO genres(name) VALUES (?) RETURNING id", Long.class, prefix + "genre");
	}

	// Ограничения UNIQUE и RESTRICT проверяем в настоящих завершённых транзакциях
	@org.junit.jupiter.api.AfterEach
	void cleanup() {
		jdbc.update("DELETE FROM manga WHERE starts_with(title, ?)", prefix);
		jdbc.update("DELETE FROM users WHERE starts_with(username, ?)", prefix);
		jdbc.update("DELETE FROM authors WHERE starts_with(name, ?)", prefix);
		jdbc.update("DELETE FROM genres WHERE starts_with(name, ?)", prefix);
	}

	// Одна форма используется при создании и изменении произведения
	private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder form(String path) {
		return post(path).with(user("admin").roles("ADMIN")).with(csrf())
				.param("title", prefix + "manga").param("releaseYear", "2024").param("status", "Выходит")
				.param("authorIds", "" + author).param("genreIds", "" + genre);
	}

	private long mangaId() {
		return jdbc.queryForObject("SELECT id FROM manga WHERE title=?", Long.class, prefix + "manga");
	}

	// Создаём карточку со всеми обязательными полями и связями
	@Test
	void addsManga() throws Exception {
		mvc.perform(form("/admin/manga")).andExpect(redirectedUrl("/admin/manga"));
		var item = manga.findById(mangaId()).orElseThrow();
		assertEquals(author, item.authors().get(0).id());
		assertEquals(genre, item.genres().get(0).id());
		assertEquals(2024, item.releaseYear());
	}

	// Отсутствие каждого поля даёт отдельную ошибку, карточка в базе не появляется
	@Test
	void requiresEveryField() throws Exception {
		for (String field : new String[]{"title", "releaseYear", "status", "authorIds", "genreIds"}) {
			// Отправляем форму без одного обязательного поля
			var request = post("/admin/manga").with(user("admin").roles("ADMIN")).with(csrf());
			if (!field.equals("title")) request.param("title", prefix + "manga");
			if (!field.equals("releaseYear")) request.param("releaseYear", "2024");
			if (!field.equals("status")) request.param("status", "Выходит");
			if (!field.equals("authorIds")) request.param("authorIds", "" + author);
			if (!field.equals("genreIds")) request.param("genreIds", "" + genre);
			var result = mvc.perform(request).andExpect(status().isOk()).andExpect(view().name("admin/manga-form")).andReturn();
			var errors = (java.util.Map<?, ?>) result.getModelAndView().getModel().get("fieldErrors");
			assertTrue(errors.get(field).toString().startsWith("Заполните поле “"));
		}
		assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM manga WHERE title=?", Long.class, prefix + "manga"));
	}

	// После изменения заменяются и поля, и списки связей
	@Test
	void updatesMangaAndKeepsInvalidEditUnchanged() throws Exception {
		mvc.perform(form("/admin/manga"));
		long id = mangaId();
		mvc.perform(form("/admin/manga/" + id).param("description", "Новое описание"))
				.andExpect(redirectedUrl("/admin/manga"));
		assertEquals("Новое описание", manga.findById(id).orElseThrow().description());
		mvc.perform(post("/admin/manga/" + id).with(user("admin").roles("ADMIN")).with(csrf()))
				.andExpect(view().name("admin/manga-form"));
		assertEquals("Новое описание", manga.findById(id).orElseThrow().description());
	}

	// При удалении PostgreSQL очищает коллекцию и оценки без отдельных DELETE в приложении
	@Test
	void deletesMangaWithPersonalData() throws Exception {
		mvc.perform(form("/admin/manga"));
		long id = mangaId();
		jdbc.update("INSERT INTO user_collection(user_id,manga_id,reading_status) SELECT id,?,'READING' FROM users WHERE username=?", id, reader);
		jdbc.update("INSERT INTO manga_ratings(user_id,manga_id,score) SELECT id,?,8 FROM users WHERE username=?", id, reader);
		mvc.perform(post("/admin/manga/" + id + "/remove").with(user("admin").roles("ADMIN")).with(csrf()))
				.andExpect(redirectedUrl("/admin/manga"));
		assertTrue(manga.findById(id).isEmpty());
		assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM user_collection WHERE manga_id=?", Long.class, id));
		assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM manga_ratings WHERE manga_id=?", Long.class, id));
	}

	// Один сценарий проверяет добавление, переименование и удаление обоих справочников
	@Test
	void dictionaryCrud() throws Exception {
		for (String kind : new String[]{"genres", "authors"}) {
			String name = prefix + kind;
			mvc.perform(post("/admin/" + kind).with(user("admin").roles("ADMIN")).with(csrf()).param("name", name))
					.andExpect(redirectedUrl("/admin/" + kind));
			// Название таблицы берём только из двух фиксированных вариантов теста
			long id = jdbc.queryForObject("SELECT id FROM " + kind + " WHERE name=?", Long.class, name);
			mvc.perform(post("/admin/" + kind + "/" + id).with(user("admin").roles("ADMIN")).with(csrf()).param("name", name + "new"))
					.andExpect(flash().attribute("adminMessage", "Изменения сохранены"));
			assertEquals(name + "new", jdbc.queryForObject("SELECT name FROM " + kind + " WHERE id=?", String.class, id));
			mvc.perform(post("/admin/" + kind + "/" + id + "/remove").with(user("admin").roles("ADMIN")).with(csrf()))
					.andExpect(flash().attribute("adminMessage", "Запись удалена"));
		}
	}

	// Уникальность запрещает и повторное добавление, и переименование в занятое имя
	@Test
	void rejectsDuplicateDictionaryNames() throws Exception {
		for (String kind : new String[]{"genres", "authors"}) {
			String original = prefix + (kind.equals("genres") ? "genre" : "author");
			String message = kind.equals("genres") ? "Такой жанр уже есть" : "Такой автор уже есть";
			mvc.perform(post("/admin/" + kind).with(user("admin").roles("ADMIN")).with(csrf()).param("name", original))
					.andExpect(flash().attribute("adminError", message));
			long id = jdbc.queryForObject("INSERT INTO " + kind + "(name) VALUES (?) RETURNING id", Long.class, prefix + kind);
			mvc.perform(post("/admin/" + kind + "/" + id).with(user("admin").roles("ADMIN")).with(csrf()).param("name", original))
					.andExpect(flash().attribute("adminError", message));
		}
	}

	// Связанные справочники нельзя удалить, внешние ключи сохраняют связи каталога
	@Test
	void cannotDeleteUsedDictionaryEntries() throws Exception {
		mvc.perform(form("/admin/manga"));
		mvc.perform(post("/admin/genres/" + genre + "/remove").with(user("admin").roles("ADMIN")).with(csrf()))
				.andExpect(flash().attribute("adminError", "Нельзя удалить жанр: он указан у манги в каталоге. Сначала уберите его у этой манги"));
		mvc.perform(post("/admin/authors/" + author + "/remove").with(user("admin").roles("ADMIN")).with(csrf()))
				.andExpect(flash().attribute("adminError", "Нельзя удалить автора: он указан у манги в каталоге. Сначала уберите его у этой манги"));
		assertEquals(1, manga.findById(mangaId()).orElseThrow().genres().size());
	}

	// Проверяем GET и все виды POST, включая прямые запросы и отсутствие CSRF
	@Test
	void protectsAllAdminRoutes() throws Exception {
		for (String path : new String[]{"/admin", "/admin/manga", "/admin/manga/new", "/admin/manga/1/edit", "/admin/genres", "/admin/authors"}) {
			mvc.perform(get(path)).andExpect(status().is3xxRedirection());
			mvc.perform(get(path).with(user(reader))).andExpect(status().isForbidden());
			if (!path.contains("/1/")) mvc.perform(get(path).with(user("admin").roles("ADMIN"))).andExpect(status().is(org.hamcrest.Matchers.anyOf(org.hamcrest.Matchers.is(200), org.hamcrest.Matchers.is(302))));
		}
		for (String path : new String[]{"/admin/manga", "/admin/manga/1", "/admin/manga/1/remove", "/admin/genres", "/admin/genres/1", "/admin/genres/1/remove", "/admin/authors", "/admin/authors/1", "/admin/authors/1/remove"}) {
			mvc.perform(post(path).with(csrf())).andExpect(status().is3xxRedirection());
			mvc.perform(post(path).with(user(reader)).with(csrf())).andExpect(status().isForbidden());
			mvc.perform(post(path).with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
		}
	}

	// Развёртывание создаёт BCrypt-аккаунт один раз и не меняет его при повторном запуске
	@Test
	void createsAdminAtDeploymentAndPreservesPassword() throws Exception {
		String name = prefix + "root";
		var initializer = new mangalog.config.AdminInitializer(users, encoder, name, password);
		initializer.run(null);
		var admin = users.findByUsername(name);
		assertEquals("ADMIN", admin.getRole());
		assertTrue(encoder.matches(password, admin.getPasswordHash()));
		initializer.run(null);
		assertEquals(admin.getPasswordHash(), users.findByUsername(name).getPasswordHash());
		assertTrue(details.loadUserByUsername(name).getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));
		var login = mvc.perform(post("/login").with(csrf()).param("username", name).param("password", password)).andReturn();
		var session = (org.springframework.mock.web.MockHttpSession) login.getRequest().getSession(false);
		mvc.perform(get("/admin/manga").session(session)).andExpect(status().isOk());
		mvc.perform(get("/collection").session(session)).andExpect(status().isOk());
	}

	// Наличие администратора останавливает создание даже с другим логином в настройках
	@Test
	void existingAdminPreventsNewBootstrapAccount() {
		String adminName = prefix + "root";
		String anotherName = prefix + "another";
		String hash = encoder.encode(password);
		users.createAdmin(adminName, hash);
		assertTrue(users.existsAdmin());
		long count = users.count();

		new mangalog.config.AdminInitializer(users, encoder, anotherName, password).run(null);
		// При готовом администраторе настройки создания больше не обязательны
		new mangalog.config.AdminInitializer(users, encoder, "!", "bad").run(null);
		new mangalog.config.AdminInitializer(users, encoder, reader, password).run(null);

		assertNull(users.findByUsername(anotherName));
		assertEquals(count, users.count());
		assertEquals(hash, users.findByUsername(adminName).getPasswordHash());
		assertEquals("ADMIN", users.findByUsername(adminName).getRole());
		assertEquals("READER", users.findByUsername(reader).getRole());
	}

	// Регистрация не принимает административную роль, существующего читателя нельзя повысить настройкой
	@Test
	void registrationRemainsReaderAndBootstrapCannotPromote() throws Exception {
		String name = prefix + "registered";
		mvc.perform(post("/register").with(csrf()).param("username", name).param("password", password).param("role", "ADMIN"));
		assertEquals("READER", users.findByUsername(name).getRole());
		assertThrows(IllegalStateException.class, () -> new mangalog.config.AdminInitializer(users, encoder, reader, password).run(null));
		assertThrows(IllegalStateException.class, () -> new mangalog.config.AdminInitializer(users, encoder, name, "").run(null));
	}
}
