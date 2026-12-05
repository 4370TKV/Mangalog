package mangalog.controller;

import mangalog.model.Manga;
import mangalog.service.MangaService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

// Данные для HTML-страниц каталога и манги через общий сервис поиска
@Controller
public class CatalogPageController {
	private final MangaService service;

	public CatalogPageController(MangaService service) {
		this.service = service;
	}

	// Получаем поиск и фильтры из адреса, например /catalog?q=текст&genreId=3
	@GetMapping("/catalog")
	public String catalog(@RequestParam(defaultValue = "") String q,
			@RequestParam(required = false) Long genreId, @RequestParam(required = false) Long authorId,
			@RequestParam(defaultValue = "title") String sort, Model model) {
		// Передаём найденную мангу в mangaList, а справочники authors и genres используем для фильтров
		model.addAttribute("mangaList", service.find(q, genreId, authorId, sort));
		model.addAttribute("authors", service.authors());
		model.addAttribute("genres", service.genres());

		// Возвращаем в форму текст поиска и выбранные значения, чтобы сохранить их после отправки
		model.addAttribute("q", q);
		model.addAttribute("genreId", genreId);
		model.addAttribute("authorId", authorId);
		model.addAttribute("sort", sort);
		// Возвращаем имя шаблона templates/catalog.html, который использует данные из Model
		return "catalog";
	}

	// Подготавливаем одно произведение для страницы manga.html
	@GetMapping("/catalog/{id}")
	public String manga(@PathVariable long id, Model model) {
		// Берём id из адреса страницы и возвращаем 404, если такого произведения нет
		Manga manga = service.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		// Под именем manga шаблон получит произведение вместе со всеми авторами и жанрами
		model.addAttribute("manga", manga);
		return "manga";
	}

	// Если сервис отклонил параметры, например неизвестную сортировку, Spring отправит ответ 400 без страницы
	@ExceptionHandler(IllegalArgumentException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	@ResponseBody
	public void invalidParameter() {
	}
}
