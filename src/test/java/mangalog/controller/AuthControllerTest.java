package mangalog.controller;

import mangalog.config.SecurityConfig;
import mangalog.service.RegistrationResult;
import mangalog.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

// MockMvc отправляет запросы контроллеру внутри теста без запуска сервера
@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerTest {

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private UserService userService;

	@MockitoBean
	private UserDetailsService userDetailsService;

	// Контроллер показывает гостю форму входа
	@Test
	void guestCanOpenLogin() throws Exception {
		mvc.perform(get("/login"))
				.andExpect(status().isOk())
				.andExpect(view().name("login"));
	}

	// После успешной регистрации контроллер возвращает пользователя на страницу входа
	@Test
	void successfulRegistrationRedirectsToLogin() throws Exception {
		when(userService.register("reader", "password")).thenReturn(RegistrationResult.OK);

		mvc.perform(post("/register").with(csrf())
				.param("username", "reader")
				.param("password", "password"))
				.andExpect(status().isFound())
				.andExpect(redirectedUrl("/login?registered"));
	}

	@Test
	void showsTakenUsernameError() throws Exception {
		checkRegistrationError("reader", "password", RegistrationResult.TAKEN, "Логин уже занят");
	}

	@Test
	void showsInvalidUsernameError() throws Exception {
		checkRegistrationError("ab", "password", RegistrationResult.INVALID_USERNAME,
				"Логин: 3–32 символа, латинские буквы, цифры и «_»");
	}

	@Test
	void showsShortPasswordError() throws Exception {
		checkRegistrationError("reader", "1234567", RegistrationResult.PASSWORD_TOO_SHORT,
				"Пароль должен содержать от 8 до 18 символов");
	}

	@Test
	void showsLongPasswordError() throws Exception {
		checkRegistrationError("reader", "я".repeat(19), RegistrationResult.PASSWORD_TOO_LONG,
				"Пароль должен содержать от 8 до 18 символов");
	}

	// После ошибки браузер снова открывает /login
	// Через flash-атрибуты контроллер передаёт форме сообщение и введённый логин, пароль туда не попадает
	private void checkRegistrationError(String username, String password,
										RegistrationResult result, String message) throws Exception {
		when(userService.register(username, password)).thenReturn(result);

		mvc.perform(post("/register").with(csrf())
				.param("username", username)
				.param("password", password))
				.andExpect(redirectedUrl("/login"))
				.andExpect(flash().attribute("registrationError", message))
				.andExpect(flash().attribute("username", username))
				.andExpect(flash().attributeCount(2));
	}

	// Spring Security отклоняет форму без CSRF-токена ещё до вызова сервиса
	@Test
	void registrationWithoutCsrfIsRejected() throws Exception {
		mvc.perform(post("/register").param("username", "reader")
				.param("password", "password"))
				.andExpect(status().isForbidden());
		verifyNoInteractions(userService);
	}
}
