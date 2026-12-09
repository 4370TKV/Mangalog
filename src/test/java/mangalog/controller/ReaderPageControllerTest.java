package mangalog.controller;

import mangalog.config.SecurityConfig;
import mangalog.service.RecommendationService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.thymeleaf.autoconfigure.ThymeleafAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Проверяем маршрутизацию и модель, не требуя готового интерфейса рекомендаций
@WebMvcTest(controllers = ReaderPageController.class, excludeAutoConfiguration = ThymeleafAutoConfiguration.class,
		properties = {"spring.mvc.view.prefix=/views/", "spring.mvc.view.suffix=.html"})
@Import(SecurityConfig.class)
class ReaderPageControllerTest {
	@Autowired private MockMvc mvc;
	@MockitoBean private RecommendationService service;

	// Сохраняем сообщение для формы входа и адрес возврата
	@Test
	void guestGoesToLogin() throws Exception {
		mvc.perform(get("/recommendations")).andExpect(redirectedUrl("/login?returnTo=%2Frecommendations"))
				.andExpect(flash().attribute("loginMessage", "Войдите или зарегистрируйтесь, чтобы получать рекомендации"));
	}

	// Передаём данные только для вошедшего читателя
	@Test
	void readerReceivesModel() throws Exception {
		when(service.find("reader")).thenReturn(new RecommendationService.Result(List.of(), "Отметьте любимую мангу, чтобы получать рекомендации"));
		mvc.perform(get("/recommendations").with(user("reader"))).andExpect(status().isOk())
				.andExpect(view().name("recommendations")).andExpect(model().attribute("recommendations", List.of()))
				.andExpect(model().attribute("recommendationMessage", "Отметьте любимую мангу, чтобы получать рекомендации"));
	}
}
