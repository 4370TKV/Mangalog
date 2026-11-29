package mangalog.controller;

import mangalog.model.Author;
import mangalog.model.Manga;
import mangalog.service.MangaService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

// Страницы используют тот же сервис поиска, что и JSON API
@Controller
public class CatalogPageController {
	private final MangaService service;

	public CatalogPageController(MangaService service) {
		this.service = service;
	}

	@GetMapping("/catalog")
	public String catalog(@RequestParam(defaultValue = "") String q,
			@RequestParam(required = false) Long genreId, @RequestParam(required = false) Long authorId,
			@RequestParam(defaultValue = "title") String sort, Model model) {
		// В mangaList кладём результат поиска, а в authors и genres — все варианты для выпадающих списков
		model.addAttribute("mangaList", service.find(q, genreId, authorId, sort));
		model.addAttribute("authors", service.authors());
		model.addAttribute("genres", service.genres());

		// Эти значения нужны форме, чтобы после поиска сохранить текст и выбранные фильтры
		model.addAttribute("q", q);
		model.addAttribute("genreId", genreId);
		model.addAttribute("authorId", authorId);
		model.addAttribute("sort", sort);
		return "catalog";
	}

	@GetMapping("/catalog/{id}")
	public String manga(@PathVariable long id, Model model) {
		// Берём id из адреса страницы. Если сервис не нашёл мангу, возвращаем читателю ошибку 404
		Manga manga = service.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		model.addAttribute("manga", manga);
		return "manga";
	}

	@GetMapping("/authors/{id}")
	public String author(@PathVariable long id, Model model) {
		// Сначала проверяем самого автора, чтобы страница открывалась и при пустом списке произведений
		Author author = service.findAuthorById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		model.addAttribute("author", author);
		// Для списка работ выбираем только этого автора, оставляем поиск и жанр пустыми и сортируем по названию
		model.addAttribute("mangaList", service.find("", null, id, "title"));
		return "author";
	}

	// Если сервис отклонил параметры, например неизвестную сортировку, Spring отправит ответ 400 без страницы
	@ExceptionHandler(IllegalArgumentException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	@ResponseBody
	public void invalidParameter() {
	}
}
