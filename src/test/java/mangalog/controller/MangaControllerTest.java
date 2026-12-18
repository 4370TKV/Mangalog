package mangalog.controller;

import mangalog.config.SecurityConfig;
import mangalog.model.*;
import mangalog.service.MangaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.List;
import java.util.Optional;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Проверяем JSON API и правила доступа через MockMvc с подменённым сервисом
@WebMvcTest(MangaController.class)
@Import(SecurityConfig.class)
class MangaControllerTest {
	@Autowired private MockMvc mvc;
	// Задаём ответы сервиса через when и thenReturn, чтобы проверить работу контроллера
	@MockitoBean private MangaService service;
	private final Author author = new Author(2, "Автор");
	private final Genre genre = new Genre(3, "Жанр");
	private final Manga manga = new Manga(1, "Манга", "Описание", 2022, "Выходит",
			List.of(author), List.of(genre), null, 0);

	// Контроллер передаёт все параметры сервису и возвращает результат в JSON
	@Test
	void catalog() throws Exception {
		// Заглушка вернёт мангу только при совпадении строки поиска, обоих фильтров и сортировки
		when(service.find("ан", 3L, 2L, "year")).thenReturn(List.of(manga));
		mvc.perform(get("/api/manga")
						.param("q", "ан").param("genreId", "3").param("authorId", "2").param("sort", "year"))
				.andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("Манга"))
				.andExpect(jsonPath("$[0].authors[0].id").value(2)).andExpect(jsonPath("$[0].genres[0].id").value(3));
	}

	// Для существующей манги есть карточка, для неизвестного номера — ответ 404
	@Test
	void details() throws Exception {
		when(service.findById(1)).thenReturn(Optional.of(manga));
		mvc.perform(get("/api/manga/1"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.description").value("Описание"))
				.andExpect(jsonPath("$.releaseYear").value(2022)).andExpect(jsonPath("$.status").value("Выходит"))
				.andExpect(jsonPath("$.averageRating").value(org.hamcrest.Matchers.nullValue()))
				.andExpect(jsonPath("$.ratingCount").value(0));
		mvc.perform(get("/api/manga/999")).andExpect(status().isNotFound());
	}

	// Справочники возвращают номера и названия для фильтров
	@Test
	void dictionaries() throws Exception {
		when(service.genres()).thenReturn(List.of(genre));
		when(service.authors()).thenReturn(List.of(author));
		mvc.perform(get("/api/genres")).andExpect(jsonPath("$[0].name").value("Жанр"));
		mvc.perform(get("/api/authors")).andExpect(jsonPath("$[0].name").value("Автор"));
	}

	// Ошибки входных параметров получают статус 400
	@Test
	void invalidParameters() throws Exception {
		when(service.find("", null, null, "wrong")).thenThrow(new IllegalArgumentException());
		mvc.perform(get("/api/manga?sort=wrong")).andExpect(status().isBadRequest());
		mvc.perform(get("/api/manga?genreId=x")).andExpect(status().isBadRequest());
	}
	// Для защищённой страницы и POST к каталогу гость должен войти
	@Test
	void guestCanOnlyReadCatalog() throws Exception {
		mvc.perform(get("/success")).andExpect(redirectedUrl("/login"));
		mvc.perform(post("/api/manga").with(csrf())).andExpect(redirectedUrl("/login"));
	}
}
