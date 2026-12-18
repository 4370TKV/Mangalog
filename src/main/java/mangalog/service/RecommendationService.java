package mangalog.service;

import mangalog.model.Genre;
import mangalog.model.Author;
import mangalog.model.Manga;
import mangalog.model.Recommendation;
import mangalog.repository.MangaRepository;
import mangalog.repository.RecommendationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class RecommendationService {
	private final RecommendationRepository repository;
	private final MangaRepository manga;
	private final CollectionService collection;
	private final MangaService mangaService;

	public RecommendationService(RecommendationRepository repository, MangaRepository manga,
			CollectionService collection, MangaService mangaService) {
		this.repository = repository;
		this.manga = manga;
		this.collection = collection;
		this.mangaService = mangaService;
	}

	// Читаем все части результата в одном снимке базы, даже если коллекция меняется параллельно
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public Result find(String username) {
		return find(username, "", null, null, "weight");
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public Result find(String username, String q, Long genreId, Long authorId, String sort) {
		return find(username, q, genreId, authorId, "", sort);
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public Result find(String username, String q, Long genreId, Long authorId, String status, String sort) {
		if (username == null || username.isBlank()) {
			throw new IllegalArgumentException("Нужен вошедший пользователь");
		}
		String query = q == null ? "" : q;
		if ((genreId != null && genreId <= 0) || (authorId != null && authorId <= 0)
				|| (!status.isBlank() && !mangaService.releaseStatuses().contains(status))
				|| !List.of("weight", "title", "title_desc", "year", "year_asc", "rating", "rating_asc").contains(sort)) {
			throw new IllegalArgumentException("Неверные параметры рекомендаций");
		}
		boolean hasFavorites = collection.entries(username).values().stream().anyMatch(entry -> entry.favorite());
		if (!hasFavorites) {
			return new Result(List.of(), "Отметьте любимую мангу, чтобы получать рекомендации");
		}
		Map<Long, Long> weights = repository.weights(username);
		Map<Long, Long> candidates = repository.candidates(username, query, genreId, authorId, status, sort);
		List<Manga> titles = manga.findByIds(new ArrayList<>(candidates.keySet()));
		List<Recommendation> result = new ArrayList<>();
		// Сохраняем порядок PostgreSQL, загрузка общих карточек отсортирована по названию
		for (var candidate : candidates.entrySet()) {
			for (Manga title : titles) {
				if (title.id() == candidate.getKey()) {
					List<Genre> matched = new ArrayList<>();
					for (Genre genre : title.genres()) {
						if (weights.containsKey(genre.id())) {
							matched.add(genre);
						}
					}
					result.add(new Recommendation(title, candidate.getValue(), matched));
				}
			}
		}
		String message = result.isEmpty()
			? (!query.isBlank() || genreId != null || authorId != null || !status.isBlank()
						? "Манга по вашему запросу не найдена. Измените запрос или сбросьте фильтры"
						: "Новых рекомендаций по вашим жанрам пока нет") : null;
		return new Result(result, message);
	}

	public List<Author> authors() {
		return mangaService.authors();
	}

	public List<Genre> genres() {
		return mangaService.genres();
	}

	public List<String> releaseStatuses() {
		return mangaService.releaseStatuses();
	}

	// Передаём список и сообщение вместе, чтобы контроллер не повторял правила пустых состояний
	public record Result(List<Recommendation> recommendations, String message) {
	}
}
