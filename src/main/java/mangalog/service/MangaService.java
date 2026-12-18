package mangalog.service;

import mangalog.model.*;
import mangalog.repository.*;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Optional;
import java.text.Collator;
import java.util.Comparator;
import java.util.Locale;

// Сервис проверяет параметры каталога до обращения к базе
@Service
public class MangaService {
	private final MangaRepository manga;
	private final AuthorRepository authors;
	private final GenreRepository genres;

	// Получаем репозитории произведений и справочников через конструктор
	public MangaService(MangaRepository manga, AuthorRepository authors, GenreRepository genres) {
		this.manga = manga;
		this.authors = authors;
		this.genres = genres;
	}

	// Проверяем фильтры и сортировку до выполнения запроса к базе
	public List<Manga> find(String q, Long genreId, Long authorId, String sort) {
		checkFilters(genreId, authorId, sort);
		return manga.find(q, genreId, authorId, sort, null);
	}

	// Для коллекции применяем те же проверки, а в репозиторий передаём владельца и раздел
	public List<Manga> findCollection(String username, String q, Long genreId, Long authorId,
			ReadingStatus status, boolean favorites) {
		return findCollection(username, q, genreId, authorId, status, favorites, "title");
	}

	public List<Manga> findCollection(String username, String q, Long genreId, Long authorId,
			ReadingStatus status, boolean favorites, String sort) {
		// Поиск коллекции требует владельца и не должен превращаться в общий каталог
		if (username == null || username.isBlank()) {
			throw new IllegalArgumentException("Пользователь не указан");
		}
		checkFilters(genreId, authorId, sort);
		return manga.findCollection(username, q, genreId, authorId, status, favorites, sort);
	}

	private void checkFilters(Long genreId, Long authorId, String sort) {
		// Если читатель не выбрал жанр или автора, соответствующий id будет null
		checkId(genreId);
		checkId(authorId);
		// Принимаем только перечисленные режимы сортировки, чтобы отклонить неизвестные значения
		if (!List.of("title", "title_desc", "year", "year_asc", "rating", "rating_asc").contains(sort)) {
			throw new IllegalArgumentException("Неизвестная сортировка");
		}
	}

	// Получаем карточку по id, а при её отсутствии возвращаем пустой Optional
	public Optional<Manga> findById(long id) {
		checkId(id);
		// По одному id база вернёт максимум одну мангу. Если строк нет, findFirst вернёт пустой Optional
		return manga.find("", null, null, "title", id).stream().findFirst();
	}

	// Допускаем null для снятого фильтра, а заданный id должен быть положительным
	private void checkId(Long id) {
		if (id != null && id <= 0) {
			throw new IllegalArgumentException("Номер должен быть положительным");
		}
	}

	// Получаем полный справочник авторов для формы каталога
	public List<Author> authors() {
		Comparator<String> order = russianNames();
		return authors.findAll().stream().sorted(Comparator.comparing(Author::name, order).thenComparingLong(Author::id)).toList();
	}

	// Получаем полный справочник жанров для формы каталога
	public List<Genre> genres() {
		Comparator<String> order = russianNames();
		return genres.findAll().stream().sorted(Comparator.comparing(Genre::name, order).thenComparingLong(Genre::id)).toList();
	}

	public List<String> releaseStatuses() {
		return List.of("Выходит", "Завершена", "Приостановлена");
	}

	private Comparator<String> russianNames() {
		Collator collator = Collator.getInstance(Locale.forLanguageTag("ru"));
		collator.setStrength(Collator.PRIMARY);
		return collator::compare;
	}
}
