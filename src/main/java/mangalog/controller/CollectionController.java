package mangalog.controller;

import mangalog.model.CollectionEntry;
import mangalog.model.ReadingStatus;
import mangalog.service.CollectionService;
import mangalog.service.MangaService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.security.Principal;
import java.util.Map;

// Страница коллекции и POST-обработчики её форм
@Controller
public class CollectionController {
	private final CollectionService collection;
	private final MangaService manga;

	public CollectionController(CollectionService collection, MangaService manga) {
		this.collection = collection;
		this.manga = manga;
	}

	// Передаём список выбранного раздела, счётчики и варианты фильтров в шаблон
	@GetMapping("/collection")
	public String index(@RequestParam(defaultValue = "ALL") String section,
			@RequestParam(defaultValue = "") String q,
			@RequestParam(required = false) Long genreId, @RequestParam(required = false) Long authorId,
			@RequestParam(defaultValue = "") String status,
			@RequestParam(defaultValue = "title") String sort,
			Principal principal, Model model) {
		if (principal == null) {
			return "collection";
		}
		String username = principal.getName();
		if (!status.isBlank() && !manga.releaseStatuses().contains(status)) {
			throw new IllegalArgumentException("Неизвестный статус выхода");
		}
		Map<Long, CollectionEntry> entries = collection.entries(username);
		model.addAttribute("mangaList", collection.find(username, section, q, genreId, authorId, sort).stream()
				.filter(item -> status.isBlank() || item.status().equals(status)).toList());
		model.addAttribute("collectionEntries", entries);
		model.addAttribute("sectionCounts", collection.counts(entries));
		model.addAttribute("readingStatuses", ReadingStatus.values());
		model.addAttribute("collectionEmpty", entries.isEmpty());
		model.addAttribute("authors", manga.authors());
		model.addAttribute("genres", manga.genres());
		model.addAttribute("statuses", manga.releaseStatuses());
		model.addAttribute("section", section);
		model.addAttribute("q", q);
		model.addAttribute("genreId", genreId);
		model.addAttribute("authorId", authorId);
		model.addAttribute("status", status);
		model.addAttribute("sort", sort);
		return "collection";
	}

	// Логин берём только из Principal, владелец коллекции не передаётся полем формы
	@PostMapping("/collection/{mangaId}/status")
	public String status(@PathVariable long mangaId, @RequestParam ReadingStatus status, Principal principal) {
		if (!collection.setStatus(principal.getName(), mangaId, status)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Манга не найдена");
		}
		return "redirect:/catalog/" + mangaId;
	}

	// При отсутствии личной записи возвращаем 409, чтобы отклонить отметку любимого
	@PostMapping("/collection/{mangaId}/favorite")
	public String favorite(@PathVariable long mangaId, @RequestParam boolean favorite, Principal principal) {
		if (!collection.setFavorite(principal.getName(), mangaId, favorite)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Сначала добавьте мангу в коллекцию");
		}
		return "redirect:/catalog/" + mangaId;
	}

	// После удаления открываем коллекцию, где запись уже отсутствует
	@PostMapping("/collection/{mangaId}/remove")
	public String remove(@PathVariable long mangaId, Principal principal) {
		collection.remove(principal.getName(), mangaId);
		return "redirect:/catalog/" + mangaId;
	}

	// Неизвестный раздел и неверные номера фильтров дают ответ 400
	@ExceptionHandler(IllegalArgumentException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	@ResponseBody
	public void invalidParameter() {
	}
}
