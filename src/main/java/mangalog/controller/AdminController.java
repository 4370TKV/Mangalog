package mangalog.controller;

import mangalog.model.AdminMangaForm;
import mangalog.service.AdminCatalogService;
import mangalog.service.AdminDictionaryService;
import mangalog.service.MangaService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.LinkedHashMap;
import java.util.Map;

// Адреса административных страниц защищены ролью ADMIN в SecurityConfig
@Controller
@RequestMapping("/admin")
public class AdminController {
	private final AdminCatalogService catalog;
	private final AdminDictionaryService dictionaries;
	private final MangaService manga;

	public AdminController(AdminCatalogService catalog, AdminDictionaryService dictionaries, MangaService manga) {
		this.catalog = catalog;
		this.dictionaries = dictionaries;
		this.manga = manga;
	}

	@GetMapping
	public String index() {
		return "redirect:/admin/manga";
	}

	@GetMapping("/manga")
	public String catalog(Model model) {
		model.addAttribute("mangaList", manga.find("", null, null, "title"));
		return "admin/catalog";
	}

	@GetMapping("/manga/new")
	public String newManga(Model model) {
		model.addAttribute("form", new AdminMangaForm("", "", null, "", java.util.List.of(), java.util.List.of()));
		return mangaForm(null, model);
	}

	@GetMapping("/manga/{id}/edit")
	public String editManga(@PathVariable long id, Model model) {
		var item = manga.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		model.addAttribute("form", new AdminMangaForm(item.title(), item.description(), item.releaseYear(), item.status(),
				item.authors().stream().map(a -> a.id()).toList(), item.genres().stream().map(g -> g.id()).toList()));
		return mangaForm(id, model);
	}

	// Одни и те же поля принимаем для создания и изменения карточки
	@PostMapping({"/manga", "/manga/{id}"})
	public String saveManga(@PathVariable(required = false) Long id, @ModelAttribute("form") AdminMangaForm form,
			BindingResult binding, Model model, RedirectAttributes redirect) {
		Map<String, String> errors = new LinkedHashMap<>(catalog.validate(form));
		// Например, текст вместо года не должен доходить до SQL или терять введённые данные
		for (var error : binding.getFieldErrors()) errors.put(error.getField(), "Введите корректное значение");
		if (errors.isEmpty()) {
			try {
				catalog.save(id, form);
				redirect.addFlashAttribute("adminMessage", "Изменения сохранены");
				return "redirect:/admin/manga";
			} catch (DuplicateKeyException exception) {
				errors.put("title", "Манга с таким названием уже есть");
			} catch (DataIntegrityViolationException exception) {
				errors.put("form", "Справочники изменились, проверьте выбранных авторов и жанры");
			}
		}
		model.addAttribute("fieldErrors", errors);
		return mangaForm(id, model);
	}

	// Удаление выполняем только POST-запросом с CSRF-токеном
	@PostMapping("/manga/{id}/remove")
	public String removeManga(@PathVariable long id, RedirectAttributes redirect) {
		catalog.remove(id);
		redirect.addFlashAttribute("adminMessage", "Манга удалена");
		return "redirect:/admin/manga";
	}

	private String mangaForm(Long id, Model model) {
		model.addAttribute("mangaId", id);
		model.addAttribute("authors", manga.authors());
		model.addAttribute("genres", manga.genres());
		model.addAttribute("statuses", java.util.List.of("Выходит", "Завершена", "Приостановлена"));
		return "admin/manga-form";
	}

	@GetMapping({"/genres", "/authors"})
	public String dictionary(jakarta.servlet.http.HttpServletRequest request, Model model) {
		boolean authors = request.getRequestURI().substring(request.getContextPath().length()).endsWith("/authors");
		model.addAttribute("kind", authors ? "authors" : "genres");
		model.addAttribute("items", authors ? manga.authors() : manga.genres());
		return "admin/dictionary";
	}

	// Разрешаем только два явно перечисленных справочника
	@PostMapping({"/genres", "/genres/{id}", "/authors", "/authors/{id}"})
	public String saveDictionary(@PathVariable(required = false) Long id, @RequestParam(defaultValue = "") String name,
			jakarta.servlet.http.HttpServletRequest request, RedirectAttributes redirect) {
		boolean author = request.getRequestURI().substring(request.getContextPath().length()).startsWith("/admin/authors");
		try {
			dictionaries.save(author ? AdminDictionaryService.Kind.AUTHORS : AdminDictionaryService.Kind.GENRES, id, name);
			redirect.addFlashAttribute("adminMessage", "Изменения сохранены");
		} catch (DuplicateKeyException exception) {
			redirect.addFlashAttribute("adminError", author ? "Такой автор уже есть" : "Такой жанр уже есть");
		} catch (IllegalArgumentException exception) {
			redirect.addFlashAttribute("adminError", author ? "Заполните поле “Имя автора”" : "Заполните поле “Название жанра”");
		}
		// Возвращаем введённое имя без HTML-разметки, выводить его нужно через th:text или th:field
		redirect.addFlashAttribute("submittedName", name);
		redirect.addFlashAttribute("editedId", id);
		return "redirect:/admin/" + (author ? "authors" : "genres");
	}

	@PostMapping({"/genres/{id}/remove", "/authors/{id}/remove"})
	public String removeDictionary(@PathVariable long id, jakarta.servlet.http.HttpServletRequest request, RedirectAttributes redirect) {
		boolean author = request.getRequestURI().substring(request.getContextPath().length()).startsWith("/admin/authors");
		try {
			dictionaries.remove(author ? AdminDictionaryService.Kind.AUTHORS : AdminDictionaryService.Kind.GENRES, id);
			redirect.addFlashAttribute("adminMessage", "Запись удалена");
		} catch (DataIntegrityViolationException exception) {
			redirect.addFlashAttribute("adminError", author
					? "Нельзя удалить автора: он указан у манги в каталоге. Сначала уберите его у этой манги"
					: "Нельзя удалить жанр: он указан у манги в каталоге. Сначала уберите его у этой манги");
		}
		return "redirect:/admin/" + (author ? "authors" : "genres");
	}
}
