package mangalog.controller;

import mangalog.config.SecurityConfig;
import mangalog.model.*;
import mangalog.service.MangaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.thymeleaf.autoconfigure.ThymeleafAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Проверяем данные для страниц и доступ гостя. HTML появится в задаче фронта
@WebMvcTest(controllers = CatalogPageController.class, excludeAutoConfiguration = ThymeleafAutoConfiguration.class, properties = {
		"spring.mvc.view.prefix=/views/", "spring.mvc.view.suffix=.html"})
@Import(SecurityConfig.class)
class CatalogPageControllerTest {
	@Autowired private MockMvc mvc;
	// Вместо базы задаём ответы сервиса прямо в тесте через when и thenReturn
	@MockitoBean private MangaService service;
	private final Author author = new Author(3, "Автор");
	private final Genre genre = new Genre(4, "Жанр");
	private final Manga manga = new Manga(1, "Манга", "Описание", 2020, "Выходит",
			List.of(author), List.of(genre), null, 0);

	// Выбираем жанр и автора вместе с поиском и проверяем, что страница получила и результат, и выбранные значения
	@Test
	void catalogKeepsFilters() throws Exception {
		when(service.find("Ман", 4L, 3L, "year")).thenReturn(List.of(manga));
		when(service.authors()).thenReturn(List.of(author));
		when(service.genres()).thenReturn(List.of(genre));
		mvc.perform(get("/catalog?q=Ман&genreId=4&authorId=3&sort=year"))
				.andExpect(status().isOk()).andExpect(view().name("catalog"))
				.andExpect(model().attribute("mangaList", List.of(manga)))
				.andExpect(model().attribute("authors", List.of(author))).andExpect(model().attribute("genres", List.of(genre)))
				.andExpect(model().attribute("q", "Ман")).andExpect(model().attribute("sort", "year"))
				.andExpect(model().attribute("genreId", 4L)).andExpect(model().attribute("authorId", 3L));
	}

	// Открываем ссылку на мангу и проверяем, что контроллер передал шаблону именно это произведение
	@Test
	void mangaCard() throws Exception {
		when(service.findById(1)).thenReturn(Optional.of(manga));
		mvc.perform(get("/catalog/1")).andExpect(status().isOk()).andExpect(view().name("manga"))
				.andExpect(model().attribute("manga", manga));
	}

	// Проверяем, что шаблон получил самого автора и список его работ
	@Test
	void authorWithWorks() throws Exception {
		when(service.findAuthorById(3)).thenReturn(Optional.of(author));
		when(service.find("", null, 3L, "title")).thenReturn(List.of(manga));
		mvc.perform(get("/authors/3")).andExpect(status().isOk()).andExpect(view().name("author"))
				.andExpect(model().attribute("author", author)).andExpect(model().attribute("mangaList", List.of(manga)));
	}

	// Задаём только автора. Для списка работ тестовый сервис по умолчанию вернёт пустой список
	@Test
	void authorWithoutWorks() throws Exception {
		when(service.findAuthorById(3)).thenReturn(Optional.of(author));
		mvc.perform(get("/authors/3")).andExpect(status().isOk())
				.andExpect(model().attribute("author", author)).andExpect(model().attribute("mangaList", List.of()));
	}

	// Открываем две ссылки с неизвестным id и в обоих случаях ожидаем ошибку 404
	@Test
	void unknownIds() throws Exception {
		mvc.perform(get("/authors/99")).andExpect(status().isNotFound());
		mvc.perform(get("/catalog/99")).andExpect(status().isNotFound());
	}

	// Передаём неизвестную сортировку и проверяем, что ошибка сервиса превращается в ответ 400
	@Test
	void invalidFilter() throws Exception {
		when(service.find("", null, null, "other")).thenThrow(new IllegalArgumentException());
		mvc.perform(get("/catalog?sort=other")).andExpect(status().isBadRequest());
	}
}
