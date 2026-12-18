package mangalog.service;

import mangalog.model.AdminMangaForm;
import mangalog.repository.MangaRepository;
import mangalog.repository.AuthorRepository;
import mangalog.repository.GenreRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@PreAuthorize("hasRole('ADMIN')")
public class AdminCatalogService {
	private final MangaRepository manga;
	private final AuthorRepository authors;
	private final GenreRepository genres;
	private final java.time.Clock clock;

	public AdminCatalogService(MangaRepository manga, AuthorRepository authors, GenreRepository genres, java.time.Clock clock) {
		this.manga = manga;
		this.authors = authors;
		this.genres = genres;
		this.clock = clock;
	}

	public int currentYear() {
		return java.time.Year.now(clock).getValue();
	}

	public boolean validYear(int year) {
		return year >= 1900 && year <= currentYear();
	}

	public String yearMessage() {
		return "Укажите год выпуска от 1900 до " + currentYear();
	}

	// Возвращаем ошибки по именам полей, чтобы интерфейс показал их возле нужного ввода
	public Map<String, String> validate(AdminMangaForm form) {
		Map<String, String> errors = new LinkedHashMap<>();
		if (form.title() == null || form.title().isBlank()) errors.put("title", "Заполните поле “Название”");
		if (form.releaseYear() == null) errors.put("releaseYear", "Заполните поле “Год выпуска”");
		else if (!validYear(form.releaseYear())) errors.put("releaseYear", yearMessage());
		if (form.status() == null || form.status().isBlank()) {
			errors.put("status", "Заполните поле “Статус выхода”");
		} else if (!List.of("Выходит", "Завершена", "Приостановлена").contains(form.status())) {
			errors.put("status", "Выберите допустимый статус выхода");
		}
		if (form.authorIds() == null || form.authorIds().isEmpty()) {
			errors.put("authorIds", "Заполните поле “Автор”");
		} else if (!authors.findAll().stream().map(a -> a.id()).toList().containsAll(form.authorIds())) {
			errors.put("authorIds", "Выберите автора из справочника");
		}
		if (form.genreIds() == null || form.genreIds().isEmpty()) {
			errors.put("genreIds", "Заполните поле “Жанр”");
		} else if (!genres.findAll().stream().map(g -> g.id()).toList().containsAll(form.genreIds())) {
			errors.put("genreIds", "Выберите жанр из справочника");
		}
		return errors;
	}

	// Ошибка любой связи откатывает и карточку, и остальные изменения
	@Transactional
	public long save(Long id, AdminMangaForm form) {
		if (!validate(form).isEmpty()) throw new IllegalArgumentException("Проверьте обязательные поля");
		if (id == null) {
			id = manga.add(form.title().strip(), form.description(), form.releaseYear(), form.status());
		} else if (!manga.update(id, form.title().strip(), form.description(), form.releaseYear(), form.status())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		manga.replaceLinks(id, form.authorIds(), form.genreIds());
		return id;
	}

	@Transactional
	public void remove(long id) {
		if (!manga.remove(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
	}
}
