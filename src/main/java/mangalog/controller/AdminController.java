package mangalog.controller;

import mangalog.model.AdminMangaForm;
import mangalog.model.Manga;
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
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToLongFunction;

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
	public String catalog(@RequestParam(defaultValue = "") String q, @RequestParam(required = false) Long authorId,
			@RequestParam(required = false) Long genreId, @RequestParam(defaultValue = "") String year,
			@RequestParam(defaultValue = "") String status, @RequestParam(defaultValue = "added_desc") String sort,
			Model model) {
		Integer selectedYear = null;
		String yearError = null;
		if (!year.isBlank()) {
			try {
				selectedYear = Integer.valueOf(year);
				if (!catalog.validYear(selectedYear)) yearError = catalog.yearMessage();
			} catch (NumberFormatException exception) {
				yearError = "Введите корректное значение";
			}
		}
		final Integer filterYear = selectedYear;
		List<Manga> all = manga.find("", null, null, "title");
		List<Manga> filtered = all.stream()
				.filter(item -> normalized(item.title()).contains(normalized(q)))
				.filter(item -> authorId == null || item.authors().stream().anyMatch(a -> a.id() == authorId))
				.filter(item -> genreId == null || item.genres().stream().anyMatch(g -> g.id() == genreId))
				.filter(item -> filterYear == null || item.releaseYear() == filterYear)
				.filter(item -> status.isBlank() || item.status().equals(status))
				.sorted(mangaOrder(sort)).toList();
		model.addAttribute("mangaList", yearError == null ? filtered : List.of());
		model.addAttribute("yearError", yearError);
		model.addAttribute("currentYear", catalog.currentYear());
		model.addAttribute("catalogEmpty", all.isEmpty());
		model.addAttribute("authors", manga.authors());
		model.addAttribute("genres", manga.genres());
		model.addAttribute("statuses", manga.releaseStatuses());
		model.addAttribute("q", q);
		model.addAttribute("authorId", authorId);
		model.addAttribute("genreId", genreId);
		model.addAttribute("year", year);
		model.addAttribute("status", status);
		model.addAttribute("sort", sort);
		return "admin/catalog";
	}

	private Comparator<Manga> mangaOrder(String sort) {
		Comparator<String> names = russianNames();
		Comparator<Manga> byId = Comparator.comparingLong(Manga::id);
		Comparator<Manga> byTitle = Comparator.comparing(Manga::title, names).thenComparing(byId);
		return switch (sort) {
			case "added_desc" -> byId.reversed();
			case "title" -> byTitle;
			case "title_desc" -> byTitle.reversed();
			case "year" -> Comparator.comparingInt(Manga::releaseYear).thenComparing(byId);
			case "year_desc" -> Comparator.comparingInt(Manga::releaseYear).reversed().thenComparing(byId);
			case "added" -> byId;
			default -> byId.reversed();
		};
	}

	private String normalized(String text) {
		return text == null ? "" : text.toLowerCase(Locale.ROOT).strip();
	}

	private Comparator<String> russianNames() {
		Collator collator = Collator.getInstance(Locale.forLanguageTag("ru"));
		collator.setStrength(Collator.PRIMARY);
		return collator::compare;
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

	// Поиск внутри списков возвращает незаписанную форму со всеми выбранными значениями
	@PostMapping("/manga/preview")
	public String previewManga(@RequestParam(required = false) Long mangaId,
			@ModelAttribute("form") AdminMangaForm form,
			BindingResult binding,
			@RequestParam(defaultValue = "") String authorQuery,
			@RequestParam(defaultValue = "") String genreQuery,
			@RequestParam(required = false) String confirmSelection,
			@RequestParam(required = false) String clearSelection, Model model) {
		// При выборе авторов и жанров сохраняем даже ошибочный ввод года без проверки
		if (binding.hasFieldErrors("releaseYear")) {
			model.addAttribute("releaseYearInput", binding.getFieldValue("releaseYear"));
			model.addAttribute("yearInvalid", true);
		}
		if ("authors".equals(clearSelection) || "genres".equals(clearSelection)) {
			form = new AdminMangaForm(form.title(), form.description(), form.releaseYear(), form.status(),
					"authors".equals(clearSelection) ? List.of() : form.authorIds(),
					"genres".equals(clearSelection) ? List.of() : form.genreIds());
		}
		model.addAttribute("form", form);
		boolean closePicker = confirmSelection != null || clearSelection != null;
		model.addAttribute("authorQuery", closePicker ? "" : authorQuery);
		model.addAttribute("genreQuery", closePicker ? "" : genreQuery);
		return mangaForm(mangaId, model);
	}

	// Одни и те же поля принимаем для создания и изменения карточки
	@PostMapping({"/manga", "/manga/{id}"})
	public String saveManga(@PathVariable(required = false) Long id, @ModelAttribute("form") AdminMangaForm form,
			BindingResult binding, Model model, RedirectAttributes redirect) {
		Map<String, String> errors = new LinkedHashMap<>(catalog.validate(form));
		// Например, текст вместо года не должен доходить до SQL или терять введённые данные
		for (var error : binding.getFieldErrors()) errors.put(error.getField(), "Введите корректное значение");
		if (binding.hasFieldErrors("releaseYear")) {
			model.addAttribute("releaseYearInput", binding.getFieldValue("releaseYear"));
			model.addAttribute("yearInvalid", true);
		}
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
		model.addAttribute("form", form);
		model.addAttribute("fieldErrors", errors);
		return mangaForm(id, model);
	}

	// Удаление выполняем только POST-запросом с CSRF-токеном
	@GetMapping("/manga/{id}/remove")
	public String confirmRemoveManga(@PathVariable long id, Model model) {
		var item = manga.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		model.addAttribute("itemName", item.title());
		model.addAttribute("itemKind", "мангу");
		model.addAttribute("removeAction", "/admin/manga/" + id + "/remove");
		model.addAttribute("cancelLink", "/admin/manga");
		return "admin/confirm-delete";
	}

	@PostMapping("/manga/{id}/remove")
	public String removeManga(@PathVariable long id, RedirectAttributes redirect) {
		catalog.remove(id);
		redirect.addFlashAttribute("adminMessage", "Манга удалена");
		return "redirect:/admin/manga";
	}

	private String mangaForm(Long id, Model model) {
		model.addAttribute("mangaId", id);
		model.addAttribute("currentYear", catalog.currentYear());
		AdminMangaForm form = (AdminMangaForm) model.getAttribute("form");
		List<Long> selectedAuthors = form.authorIds() == null ? List.of() : form.authorIds();
		List<Long> selectedGenres = form.genreIds() == null ? List.of() : form.genreIds();
		String authorQuery = (String) model.getAttribute("authorQuery");
		String genreQuery = (String) model.getAttribute("genreQuery");
		model.addAttribute("authorsEmpty", manga.authors().isEmpty());
		model.addAttribute("genresEmpty", manga.genres().isEmpty());
		model.addAttribute("authors", manga.authors().stream()
				.filter(item -> selectedAuthors.contains(item.id()) || normalized(item.name()).contains(normalized(authorQuery))).toList());
		model.addAttribute("genres", manga.genres().stream()
				.filter(item -> selectedGenres.contains(item.id()) || normalized(item.name()).contains(normalized(genreQuery))).toList());
		model.addAttribute("selectedAuthorNames", manga.authors().stream().filter(item -> selectedAuthors.contains(item.id())).map(item -> item.name()).toList());
		model.addAttribute("selectedGenreNames", manga.genres().stream().filter(item -> selectedGenres.contains(item.id())).map(item -> item.name()).toList());
		model.addAttribute("statuses", manga.releaseStatuses());
		return "admin/manga-form";
	}

	@GetMapping({"/genres", "/authors"})
	public String dictionary(jakarta.servlet.http.HttpServletRequest request,
			@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "added_desc") String sort, Model model) {
		boolean authors = request.getRequestURI().substring(request.getContextPath().length()).endsWith("/authors");
		model.addAttribute("kind", authors ? "authors" : "genres");
		if (authors) {
			model.addAttribute("dictionaryEmpty", manga.authors().isEmpty());
			model.addAttribute("items", filterDictionary(manga.authors(), q, sort, a -> a.name(), a -> a.id()));
		} else {
			model.addAttribute("dictionaryEmpty", manga.genres().isEmpty());
			model.addAttribute("items", filterDictionary(manga.genres(), q, sort, g -> g.name(), g -> g.id()));
		}
		model.addAttribute("q", q);
		model.addAttribute("sort", sort);
		return "admin/dictionary";
	}

	private <T> List<T> filterDictionary(List<T> items, String q, String sort,
			Function<T, String> name, ToLongFunction<T> id) {
		Comparator<T> byId = Comparator.comparingLong(id);
		Comparator<T> byName = Comparator.comparing(name, russianNames()).thenComparing(byId);
		Comparator<T> order = switch (sort) {
			case "added_desc" -> byId.reversed();
			case "added" -> byId;
			case "name" -> byName;
			case "name_desc" -> byName.reversed();
			default -> byId.reversed();
		};
		return items.stream().filter(item -> normalized(name.apply(item)).contains(normalized(q))).sorted(order).toList();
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

	@GetMapping({"/genres/{id}/remove", "/authors/{id}/remove"})
	public String confirmRemoveDictionary(@PathVariable long id, jakarta.servlet.http.HttpServletRequest request, Model model) {
		boolean author = request.getRequestURI().substring(request.getContextPath().length()).startsWith("/admin/authors");
		String path = author ? "authors" : "genres";
		String name = author ? manga.authors().stream().filter(a -> a.id() == id).map(a -> a.name()).findFirst().orElse(null)
				: manga.genres().stream().filter(g -> g.id() == id).map(g -> g.name()).findFirst().orElse(null);
		if (name == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		model.addAttribute("itemName", name);
		model.addAttribute("itemKind", author ? "автора" : "жанр");
		model.addAttribute("removeAction", "/admin/" + path + "/" + id + "/remove");
		model.addAttribute("cancelLink", "/admin/" + path);
		return "admin/confirm-delete";
	}
}
