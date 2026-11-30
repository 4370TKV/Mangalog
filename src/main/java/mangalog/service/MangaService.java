package mangalog.service;

import mangalog.model.*;
import mangalog.repository.*;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Optional;

// Сервис проверяет параметры каталога до обращения к базе
@Service
public class MangaService {
	private final MangaRepository manga;
	private final AuthorRepository authors;
	private final GenreRepository genres;

	public MangaService(MangaRepository manga, AuthorRepository authors, GenreRepository genres) {
		this.manga = manga;
		this.authors = authors;
		this.genres = genres;
	}

	public List<Manga> find(String q, Long genreId, Long authorId, String sort) {
		// Если читатель не выбрал жанр или автора, соответствующий id будет null
		checkId(genreId);
		checkId(authorId);
		if (!List.of("title", "title_desc", "year", "year_asc", "rating", "rating_asc").contains(sort)) {
			throw new IllegalArgumentException("Неизвестная сортировка");
		}
		return manga.find(q, genreId, authorId, sort, null);
	}

	public Optional<Manga> findById(long id) {
		checkId(id);
		// По одному id база вернёт максимум одну мангу. Если строк нет, findFirst вернёт пустой Optional
		return manga.find("", null, null, "title", id).stream().findFirst();
	}

	private void checkId(Long id) {
		if (id != null && id <= 0) {
			throw new IllegalArgumentException("Номер должен быть положительным");
		}
	}

	public List<Author> authors() {
		return authors.findAll();
	}

	// Если в адресе автора указан ноль или отрицательный id, отклоняем запрос до обращения к базе
	public Optional<Author> findAuthorById(long id) {
		checkId(id);
		return authors.findById(id);
	}

	public List<Genre> genres() {
		return genres.findAll();
	}
}
