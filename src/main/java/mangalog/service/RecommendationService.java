package mangalog.service;

import mangalog.model.Genre;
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

	public RecommendationService(RecommendationRepository repository, MangaRepository manga, CollectionService collection) {
		this.repository = repository;
		this.manga = manga;
		this.collection = collection;
	}

	// Читаем все части результата в одном снимке базы, даже если коллекция меняется параллельно
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public Result find(String username) {
		if (username == null || username.isBlank()) {
			throw new IllegalArgumentException("Нужен вошедший пользователь");
		}
		boolean hasFavorites = collection.entries(username).values().stream().anyMatch(entry -> entry.favorite());
		if (!hasFavorites) {
			return new Result(List.of(), "Отметьте любимую мангу, чтобы получать рекомендации");
		}
		Map<Long, Long> weights = repository.weights(username);
		Map<Long, Long> candidates = repository.candidates(username);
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
		return new Result(result, result.isEmpty() ? "Новых рекомендаций по вашим жанрам пока нет" : null);
	}

	// Передаём список и сообщение вместе, чтобы контроллер не повторял правила пустых состояний
	public record Result(List<Recommendation> recommendations, String message) {
	}
}
