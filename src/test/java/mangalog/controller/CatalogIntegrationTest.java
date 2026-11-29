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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/mangalog_test")
class CatalogIntegrationTest {
	@Autowired private MockMvc mvc;
	@Autowired private JdbcTemplate jdbc;

	// После регистрации читатель входит и получает через API карточку из тестовой базы
	@Test
	void readerCanRegisterLoginAndReadManga() throws Exception {
		String login = "qa_" + UUID.randomUUID().toString().substring(0, 8);
		mvc.perform(post("/register").with(csrf()).param("username", login).param("password", "test-password"))
				.andExpect(redirectedUrl("/login?registered"));
		MockHttpSession session = (MockHttpSession) mvc.perform(post("/login").with(csrf())
						.param("username", login).param("password", "test-password"))
				.andExpect(redirectedUrl("/success")).andReturn().getRequest().getSession(false);
		assertNotNull(session);
		long id = jdbc.queryForObject("INSERT INTO manga(title, release_year, status) VALUES ('Test', 2024, 'Выходит') RETURNING id", Long.class);
		mvc.perform(get("/api/manga/" + id).session(session))
				.andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id))
				.andExpect(jsonPath("$.title").value("Test"));
	}
}
