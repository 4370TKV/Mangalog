package mangalog.controller;

import mangalog.config.SecurityConfig;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Проверяем содержимое страниц коллекции и рекомендаций для гостя и читателя
@WebMvcTest(ReaderPageController.class)
@Import(SecurityConfig.class)
class ReaderPageControllerTest {

	@Autowired private MockMvc mvc;

	// Повторяем проверку приглашения войти для каждого адреса из CsvSource
	@ParameterizedTest
	@CsvSource({"collection, вести коллекцию", "recommendations, получать рекомендации"})
	void guestSeesInvitation(String page, String purpose) throws Exception {
		mvc.perform(get("/" + page))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Войдите или зарегистрируйтесь, чтобы " + purpose)))
				.andExpect(content().string(not(containsString("(пока не реализовано)"))));
	}

	// Подставляем вошедшего пользователя и проверяем имя, сообщение раздела и CSRF-токен
	@ParameterizedTest
	@CsvSource({"collection", "recommendations"})
	void readerSeesPlaceholder(String page) throws Exception {
		mvc.perform(get("/" + page).with(user("reader")))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("(пока не реализовано)")))
				.andExpect(content().string(not(containsString("Войдите или зарегистрируйтесь, чтобы"))))
				.andExpect(content().string(containsString("reader")))
				.andExpect(content().string(containsString("name=\"_csrf\"")));
	}
}
