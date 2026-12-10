package mangalog.controller;

import mangalog.model.Manga;
import mangalog.model.CollectionEntry;
import mangalog.service.MangaService;
import mangalog.service.RatingService;
import mangalog.service.CollectionService;
import mangalog.model.ReadingStatus;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

// Данные для HTML-страниц каталога и манги через общий сервис поиска
@Controller
public class CatalogPageController {
	private final MangaService service;
	private final CollectionService collection;
	private final RatingService ratings;

	public CatalogPageController(MangaService service, CollectionService collection, RatingService ratings) {
		this.collection = collection;
		this.ratings = ratings;
		this.service = service;
	}

	// Получаем поиск и фильтры из адреса, например /catalog?q=текст&genreId=3
	@GetMapping("/catalog")
	public String catalog(@RequestParam(defaultValue = "") String q,
			@RequestParam(required = false) Long genreId, @RequestParam(required = false) Long authorId,
			@RequestParam(defaultValue = "") String status,
			@RequestParam(defaultValue = "title") String sort, Model model, Principal principal) {
		if (!status.isBlank() && !service.releaseStatuses().contains(status)) {
			throw new IllegalArgumentException("Неизвестный статус выхода");
		}
		// Передаём найденную мангу в mangaList, а справочники authors и genres используем для фильтров
		model.addAttribute("mangaList", service.find(q, genreId, authorId, sort).stream()
				.filter(item -> status.isBlank() || item.status().equals(status)).toList());
		model.addAttribute("authors", service.authors());
		model.addAttribute("genres", service.genres());
		model.addAttribute("statuses", service.releaseStatuses());

		// Возвращаем в форму текст поиска и выбранные значения, чтобы сохранить их после отправки
		model.addAttribute("q", q);
		model.addAttribute("genreId", genreId);
		model.addAttribute("authorId", authorId);
		model.addAttribute("status", status);
		model.addAttribute("sort", sort);
		// Передаём личные статусы для каталога, а гостю оставляем пустую карту
		model.addAttribute("collectionEntries", principal == null ? Map.of() : collection.entries(principal.getName()));
		// Возвращаем имя шаблона templates/catalog.html с подготовленной моделью
		return "catalog";
	}

	// Подготавливаем одно произведение для страницы manga.html
	@GetMapping("/catalog/{id}")
	public String manga(@PathVariable long id, Model model, Principal principal) {
		// Берём id из адреса страницы и возвращаем 404, если такого произведения нет
		Manga manga = service.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		// Под именем manga шаблон получит произведение вместе со всеми авторами и жанрами
		model.addAttribute("manga", manga);
		// Для гостя личная запись отсутствует, для читателя форма получает статус и отметку
		CollectionEntry entry = principal == null ? null : collection.entries(principal.getName()).get(id);
		model.addAttribute("collectionEntry", entry);
		model.addAttribute("collectionMessage", principal != null && entry == null
				? "Для добавления манги в любимое сначала добавьте мангу в коллекцию" : null);
		model.addAttribute("readingStatuses", ReadingStatus.values());
		// Личную оценку передаём отдельно от среднего рейтинга, гостю она недоступна
		model.addAttribute("userRating", principal == null ? null : ratings.find(principal.getName(), id));
		return "manga";
	}

	// Если сервис отклонил параметры, например неизвестную сортировку, Spring отправит ответ 400 без страницы
	@ExceptionHandler(IllegalArgumentException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	@ResponseBody
	public void invalidParameter() {
	}
}
