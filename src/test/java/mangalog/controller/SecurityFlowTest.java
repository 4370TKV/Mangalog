package mangalog.controller;

import mangalog.config.SecurityConfig;
import mangalog.model.User;
import mangalog.repository.UserRepository;
import mangalog.service.DbUserDetailsService;
import mangalog.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// В тесте работают Spring Security и BCrypt, а Mockito заменяет репозиторий
@WebMvcTest({AuthController.class, HomeController.class})
@Import({SecurityConfig.class, DbUserDetailsService.class})
class SecurityFlowTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private PasswordEncoder encoder;

	@MockitoBean
	private UserRepository repository;

	@MockitoBean
	private UserService userService;

	// Проверяем переход с главной в каталог и требование входа для защищённого адреса
	@Test
	void guestCanOpenHomeButNotSuccess() throws Exception {
		mvc.perform(get("/")).andExpect(redirectedUrl("/catalog"));
		mvc.perform(get("/success")).andExpect(redirectedUrl("/login"));
	}

	// Spring Security сверяет неверный пароль с настоящим хешем и отклоняет вход
	@Test
	void wrongPasswordIsRejected() throws Exception {
		String hash = encoder.encode("password");
		User reader = new User(1L, "reader", hash);
		when(repository.findByUsername("reader")).thenReturn(reader);

		mvc.perform(post("/login").with(csrf())
				.param("username", "reader")
				.param("password", "wrong"))
				.andExpect(redirectedUrl("/login?error"));
	}

	// При неизвестном логине Spring Security возвращает ту же ошибку входа
	@Test
	void unknownUserIsRejected() throws Exception {
		mvc.perform(post("/login").with(csrf())
				.param("username", "unknown")
				.param("password", "password"))
				.andExpect(redirectedUrl("/login?error"));
	}

	// Spring Security отклоняет запрос на вход без CSRF-токена
	@Test
	void loginWithoutCsrfIsRejected() throws Exception {
		mvc.perform(post("/login").param("username", "reader")
				.param("password", "password"))
				.andExpect(status().isForbidden());
	}

	// Тест берёт сессию после входа и передаёт её в следующих запросах
	@Test
	void loginKeepsSessionUntilLogout() throws Exception {
		String hash = encoder.encode("password");
		User reader = new User(1L, "reader", hash);
		when(repository.findByUsername("reader")).thenReturn(reader);

		MvcResult login = mvc.perform(post("/login").with(csrf())
						.param("username", "reader")
						.param("password", "password"))
				.andExpect(redirectedUrl("/catalog"))
				.andReturn();
		// false означает, что тест берёт существующую сессию. Если вход не создал сессию, получим null
		MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
		assertNotNull(session);

		mvc.perform(get("/success").session(session)).andExpect(redirectedUrl("/catalog"));
		// Без CSRF-токена выход не проходит и сессия остаётся рабочей
		mvc.perform(post("/logout").session(session)).andExpect(status().isForbidden());
		mvc.perform(get("/success").session(session)).andExpect(redirectedUrl("/catalog"));
		// С токеном Spring Security завершает сессию и открывает гостевой каталог
		mvc.perform(post("/logout").session(session).with(csrf())).andExpect(redirectedUrl("/catalog"));
		assertTrue(session.isInvalid());
		mvc.perform(get("/success")).andExpect(redirectedUrl("/login"));
	}
}
