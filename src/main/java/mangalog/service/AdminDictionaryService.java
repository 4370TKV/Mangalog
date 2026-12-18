package mangalog.service;

import mangalog.repository.AuthorRepository;
import mangalog.repository.GenreRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
@PreAuthorize("hasRole('ADMIN')")
public class AdminDictionaryService {
	private final AuthorRepository authors;
	private final GenreRepository genres;

	public AdminDictionaryService(AuthorRepository authors, GenreRepository genres) {
		this.authors = authors;
		this.genres = genres;
	}

	// Тип выбирается контроллером из двух известных справочников, а не произвольной таблицей
	public enum Kind { AUTHORS, GENRES }

	@Transactional
	public void save(Kind kind, Long id, String name) {
		if (name == null || name.isBlank()) throw new IllegalArgumentException("Заполните поле “Название”");
		name = name.strip();
		if (id == null) {
			if (kind == Kind.AUTHORS) authors.add(name); else genres.add(name);
		} else {
			boolean changed = kind == Kind.AUTHORS ? authors.rename(id, name) : genres.rename(id, name);
			if (!changed) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
	}

	// Нарушение внешнего ключа обрабатываем после отката транзакции в контроллере
	@Transactional
	public void remove(Kind kind, long id) {
		boolean removed = kind == Kind.AUTHORS ? authors.remove(id) : genres.remove(id);
		if (!removed) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
	}
}
