package mangalog.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Проверяем настоящие шаблоны администратора и формы с CSRF на отдельной базе
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/mangalog_test")
class AdminTemplateTest {
	@Autowired private MockMvc mvc;
	@Autowired private JdbcTemplate jdbc;

	@Test
	void rendersCatalogAndEditForm() throws Exception {
		long authorId = jdbc.queryForObject("INSERT INTO authors(name) VALUES ('admin_template_author') RETURNING id", Long.class);
		long genreId = jdbc.queryForObject("INSERT INTO genres(name) VALUES ('admin_template_genre') RETURNING id", Long.class);
		mvc.perform(get("/admin/manga").with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Добавить мангу")));
		mvc.perform(get("/admin/manga/new").with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("name=\"authorIds\"")))
				.andExpect(content().string(containsString("name=\"genreIds\"")))
				.andExpect(content().string(containsString("name=\"_csrf\"")));
		long mangaId = jdbc.queryForObject("INSERT INTO manga(title,release_year,status) VALUES ('admin_template_manga',2024,'Выходит') RETURNING id", Long.class);
		jdbc.update("INSERT INTO manga_authors(manga_id,author_id) VALUES (?,?)", mangaId, authorId);
		jdbc.update("INSERT INTO manga_genres(manga_id,genre_id) VALUES (?,?)", mangaId, genreId);
		mvc.perform(get("/admin/manga/" + mangaId + "/edit").with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("action=\"/admin/manga/" + mangaId + "\"")))
				.andExpect(content().string(containsString("checked=\"checked\"")))
				.andExpect(content().string(containsString("class=\"multi-picker\"")))
				.andExpect(content().string(containsString("Поиск автора")));
		mvc.perform(post("/admin/manga/preview").with(user("admin").roles("ADMIN")).with(csrf())
				.param("mangaId", "" + mangaId).param("title", "Черновик")
				.param("authorIds", "" + authorId).param("genreIds", "" + genreId)
				.param("authorQuery", "неизвестный").param("confirmSelection", "1"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Черновик")))
				.andExpect(content().string(containsString("Авторы:</strong>")))
				.andExpect(content().string(containsString("admin_template_author")))
				.andExpect(content().string(containsString("checked=\"checked\"")));
		mvc.perform(post("/admin/manga/preview").with(user("admin").roles("ADMIN")).with(csrf())
				.param("mangaId", "" + mangaId).param("title", "Черновик")
				.param("authorIds", "" + authorId).param("genreIds", "" + genreId)
				.param("clearSelection", "authors"))
				.andExpect(status().isOk())
				.andExpect(model().attribute("selectedAuthorNames", java.util.List.of()))
				.andExpect(model().attribute("selectedGenreNames", java.util.List.of("admin_template_genre")))
				.andExpect(content().string(containsString("Черновик")));
		mvc.perform(post("/admin/manga/preview").with(user("admin").roles("ADMIN")).with(csrf())
				.param("authorIds", "" + authorId).param("genreIds", "" + genreId)
				.param("clearSelection", "genres"))
				.andExpect(status().isOk())
				.andExpect(model().attribute("selectedAuthorNames", java.util.List.of("admin_template_author")))
				.andExpect(model().attribute("selectedGenreNames", java.util.List.of()));
		mvc.perform(get("/admin/manga").with(user("admin").roles("ADMIN")))
				.andExpect(content().string(containsString("name=\"q\"")))
				.andExpect(content().string(containsString("name=\"sort\"")))
				.andExpect(content().string(containsString("Сначала добавленные позже")))
				.andExpect(content().string(containsString("href=\"/admin/manga/" + mangaId + "/remove\"")));
		mvc.perform(get("/admin/manga").param("q", "MANGA").param("authorId", "" + authorId)
				.param("genreId", "" + genreId).param("year", "2024").param("status", "Выходит")
				.param("sort", "added").with(user("admin").roles("ADMIN")))
				.andExpect(content().string(containsString("admin_template_manga")));
		mvc.perform(get("/admin/manga/" + mangaId + "/remove").with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Подтверждение удаления")))
				.andExpect(content().string(containsString("admin_template_manga")))
				.andExpect(content().string(containsString("name=\"_csrf\"")));
	}

	@Test
	void rendersRequiredFieldErrorAndDictionaryForms() throws Exception {
		jdbc.update("INSERT INTO authors(name) VALUES ('admin_template_author')");
		jdbc.update("INSERT INTO genres(name) VALUES ('admin_template_genre')");
		mvc.perform(post("/admin/manga").with(user("admin").roles("ADMIN")).with(csrf()))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Заполните поле “Название”")));
		mvc.perform(get("/admin/genres").with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("name=\"name\"")))
				.andExpect(content().string(containsString("name=\"sort\"")))
				.andExpect(content().string(containsString("name=\"q\"")));
		long genreId = jdbc.queryForObject("SELECT id FROM genres WHERE name = 'admin_template_genre'", Long.class);
		mvc.perform(get("/admin/genres/" + genreId + "/remove").with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("admin_template_genre")))
				.andExpect(content().string(containsString("name=\"_csrf\"")));
		mvc.perform(get("/admin/authors").with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Добавить автора")));
	}

	@Test
	void accountFormsAndAdminLinkFollowRole() throws Exception {
		mvc.perform(get("/catalog").param("q", "Манга").with(user("reader").roles("READER")))
				.andExpect(status().isOk());
		mvc.perform(get("/catalog").param("q", "Манга"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("/login?returnTo=")));
		mvc.perform(get("/catalog").with(user("reader").roles("READER")))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("href=\"/account\"")))
				.andExpect(content().string(containsString("Пользователь: <span>reader</span>")))
				.andExpect(content().string(not(containsString("name=\"newUsername\""))))
				.andExpect(content().string(not(containsString("Управление каталогом"))));
		mvc.perform(get("/account").with(user("reader").roles("READER")))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Смена логина/пароля")))
				.andExpect(content().string(containsString("Моя коллекция")))
				.andExpect(content().string(not(containsString("В каталог"))))
				.andExpect(content().string(containsString("value=\"reader\"")))
				.andExpect(content().string(containsString("name=\"newUsername\"")))
				.andExpect(content().string(containsString("name=\"currentPassword\"")))
				.andExpect(content().string(containsString("name=\"newPassword\"")))
				.andExpect(content().string(containsString("name=\"_csrf\"")));
		mvc.perform(get("/catalog").with(user("admin").roles("ADMIN", "READER")))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Управление каталогом")));
	}
}
