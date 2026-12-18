package mangalog.controller;

import mangalog.config.SecurityConfig;
import mangalog.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Проверяем возврат из формы входа на страницу, откуда читатель её открыл
@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class LoginReturnControllerTest {
	// Через MockMvc отправляем запросы внутри теста с настройками Spring Security
	@Autowired private MockMvc mvc;
	// Подменяем сервис регистрации, чтобы проверять возврат без подключения к базе
	@MockitoBean private UserService service;

	// Поиск и фильтры должны сохраниться при закрытии формы, даже после ошибки входа
	@Test
	void backToFilteredCatalog() throws Exception {
		MockHttpSession session = new MockHttpSession();
		// Используем адрес с поиском и фильтрами, чтобы проверить сохранение всей строки запроса
		String address = "/catalog?q=test&genreId=3&sort=year";
		mvc.perform(get("/login").param("returnTo", address).session(session))
				.andExpect(status().isOk()).andExpect(model().attribute("returnTo", address));
		mvc.perform(get("/login?error").session(session))
				.andExpect(status().isOk()).andExpect(model().attribute("returnTo", address))
				.andExpect(content().string(containsString("href=\"/login/back\"")))
				.andExpect(content().string(containsString("Неверный логин или пароль")));
		// Повторяем открытие формы после регистрации и проверяем сохранённый адрес
		mvc.perform(get("/login?registered").session(session))
				.andExpect(status().isOk()).andExpect(model().attribute("returnTo", address));
		mvc.perform(get("/login/back").session(session)).andExpect(redirectedUrl(address));
		// Проверяем удаление адреса из сессии после возврата
		assertNull(session.getAttribute("loginReturnTo"));
	}

	// Возврат работает с карточки манги и из остальных публичных разделов
	@Test
	void backToPublicPages() throws Exception {
		for (String address : new String[]{"/catalog/12", "/collection", "/recommendations"}) {
			MockHttpSession session = new MockHttpSession();
			mvc.perform(get("/login").param("returnTo", address).session(session))
					.andExpect(status().isOk())
					.andExpect(content().string(containsString("href=\"/login/back\"")));
			mvc.perform(get("/login/back").session(session)).andExpect(redirectedUrl(address));
		}
	}

	// Если читатель открыл форму напрямую, кнопка назад открывает каталог
	@Test
	void directLoginReturnsToCatalog() throws Exception {
		mvc.perform(get("/login")).andExpect(status().isOk())
				.andExpect(model().attribute("returnTo", "/catalog"));
		mvc.perform(get("/login/back")).andExpect(redirectedUrl("/catalog"));
	}

	// Ссылки на чужие сайты, форму входа и выход заменяем адресом каталога
	@Test
	void unsafeReturnAddressIsRejected() throws Exception {
		for (String address : new String[]{"https://example.com", "//example.com", "/login", "/logout",
				"/catalog/../login", "/catalog?x=%0d%0aLocation:test", "/catalog#test", "/catalog?x=\\test"}) {
			MockHttpSession session = new MockHttpSession();
			mvc.perform(get("/login").param("returnTo", address).session(session))
					.andExpect(status().isOk()).andExpect(model().attribute("returnTo", "/catalog"));
			mvc.perform(get("/login/back").session(session)).andExpect(redirectedUrl("/catalog"));
		}
	}
}
