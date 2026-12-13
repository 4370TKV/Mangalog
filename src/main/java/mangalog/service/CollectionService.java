package mangalog.service;

import mangalog.model.CollectionEntry;
import mangalog.model.Manga;
import mangalog.model.ReadingStatus;
import mangalog.repository.CollectionRepository;
import org.springframework.stereotype.Service;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Правила личной коллекции, её разделов и отметки любимого
@Service
public class CollectionService {
	private final CollectionRepository repository;
	private final MangaService mangaService;
	private final mangalog.repository.RatingRepository ratings;

	public CollectionService(CollectionRepository repository, MangaService mangaService, mangalog.repository.RatingRepository ratings) {
		this.repository = repository;
		this.ratings = ratings;
		this.mangaService = mangaService;
	}

	// Применяем раздел и фильтры только к произведениям из собственной коллекции
	public List<Manga> find(String username, String section, String q, Long genreId, Long authorId) {
		return find(username, section, q, genreId, authorId, "title");
	}

	public List<Manga> find(String username, String section, String q, Long genreId, Long authorId, String sort) {
		ReadingStatus status = null;
		if (!"ALL".equals(section) && !"FAVORITES".equals(section)) {
			status = ReadingStatus.valueOf(section);
		}
		return mangaService.findCollection(username, q, genreId, authorId, status, "FAVORITES".equals(section), sort);
	}

	// По id произведения шаблон получает личный статус и отметку любимого
	public Map<Long, CollectionEntry> entries(String username) {
		Map<Long, CollectionEntry> result = new LinkedHashMap<>();
		for (CollectionEntry entry : repository.findAll(username)) {
			result.put(entry.mangaId(), entry);
		}
		return result;
	}

	// Считаем весь состав разделов, независимо от поиска и выбранных фильтров
	public Map<String, Long> counts(Map<Long, CollectionEntry> entries) {
		Map<String, Long> result = new LinkedHashMap<>();
		result.put("ALL", (long) entries.size());
		for (ReadingStatus status : ReadingStatus.values()) {
			result.put(status.name(), 0L);
		}
		result.put("FAVORITES", 0L);
		for (CollectionEntry entry : entries.values()) {
			String status = entry.status().name();
			result.put(status, result.get(status) + 1);
			if (entry.favorite()) {
				result.put("FAVORITES", result.get("FAVORITES") + 1);
			}
		}
		return result;
	}

	// Уникальный ключ защищает от дубликатов, в том числе при одновременных запросах
	public boolean setStatus(String username, long mangaId, ReadingStatus status) {
		checkId(mangaId);
		if (status == null) {
			throw new IllegalArgumentException("Выберите статус чтения");
		}
		return repository.setStatus(username, mangaId, status);
	}

	// Возвращаем false, если произведение ещё не добавлено в личную коллекцию
	public boolean setFavorite(String username, long mangaId, boolean favorite) {
		checkId(mangaId);
		return repository.setFavorite(username, mangaId, favorite);
	}

	// Повторное удаление безопасно, если личная запись уже отсутствует
	@org.springframework.transaction.annotation.Transactional
	public void remove(String username, long mangaId) {
		checkId(mangaId);
		// Оба удаления либо сохраняются вместе, либо откатываются целиком
		ratings.remove(username, mangaId);
		repository.remove(username, mangaId);
	}

	private void checkId(long mangaId) {
		if (mangaId <= 0) {
			throw new IllegalArgumentException("Номер должен быть положительным");
		}
	}
}
