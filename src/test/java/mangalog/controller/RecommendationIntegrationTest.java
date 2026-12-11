package mangalog.controller;

import mangalog.model.Manga;
import mangalog.service.MangaService;
import mangalog.service.RatingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Используем отдельную PostgreSQL и откатываем изменения после каждого теста
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/mangalog_test")
class RecommendationIntegrationTest {
	@Autowired private RatingService ratings;
	@Autowired private mangalog.service.RecommendationService recommendations;
	@Autowired private mangalog.repository.RecommendationRepository repository;
	@Autowired private mangalog.service.CollectionService collection;
	@Autowired private MangaService manga;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private MockMvc mvc;
	private String reader;
	private String other;
	private String prefix;
	private long first;
	private long second;
	private long empty;

	private long action;
	private long drama;

	// Создаём личные жанры и произведения, чтобы другие данные базы не влияли на результат
	@BeforeEach
	void prepare() {
		prefix = "rec_" + UUID.randomUUID().toString().substring(0, 8);
		reader = prefix + "a";
		other = prefix + "b";
		jdbc.update("INSERT INTO users(username,password_hash) VALUES (?, 'test'), (?, 'test')", reader, other);
		action = jdbc.queryForObject("INSERT INTO genres(name) VALUES (?) RETURNING id", Long.class, prefix + "action");
		drama = jdbc.queryForObject("INSERT INTO genres(name) VALUES (?) RETURNING id", Long.class, prefix + "drama");
		first = createManga("favorite1", action, drama);
		second = createManga("favorite2", action);
		favorite(reader, first, mangalog.model.ReadingStatus.DROPPED);
		favorite(reader, second, mangalog.model.ReadingStatus.PLANNED);
	}

	// Добавляем связи жанров для одного тестового произведения
	private long createManga(String suffix, long... genres) {
		long id = jdbc.queryForObject("INSERT INTO manga(title,release_year,status) VALUES (?,2024,'Выходит') RETURNING id", Long.class, prefix + suffix);
		for (long genre : genres) {
			jdbc.update("INSERT INTO manga_genres VALUES (?, ?)", id, genre);
		}
		return id;
	}

	// Отметка любимого не зависит от статуса чтения
	private void favorite(String username, long id, mangalog.model.ReadingStatus status) {
		collection.setStatus(username, id, status);
		collection.setFavorite(username, id, true);
	}

	// Два любимых произведения дают вес 2, а жанр одного из них получает вес 1
	@Test
	void genreWeightsIgnoreReadingStatus() {
		assertEquals(2L, repository.weights(reader).get(action));
		assertEquals(1L, repository.weights(reader).get(drama));
	}

	// Совпадения суммируем, в пояснение включаем только любимые жанры без повторов
	@Test
	void sumsWeightsAndListsMatchedGenres() throws Exception {
		long extra = jdbc.queryForObject("INSERT INTO genres(name) VALUES (?) RETURNING id", Long.class, prefix + "extra");
		long both = createManga("both", action, drama, extra);
		long one = createManga("one", action);
		long weak = createManga("weak", drama);
		var result = recommendations.find(reader).recommendations();
		assertEquals(java.util.List.of(both, one, weak), result.stream().map(r -> r.manga().id()).toList());
		assertEquals(3, result.get(0).weight());
		assertEquals(java.util.Set.of(action, drama), result.get(0).matchedGenres().stream().map(g -> g.id()).collect(java.util.stream.Collectors.toSet()));
		mvc.perform(get("/recommendations").with(user(reader)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString(prefix + "both")))
				.andExpect(content().string(containsString("Подходит по жанрам")))
				.andExpect(content().string(not(containsString("(пока не реализовано)"))));
	}

	// Фильтруем до ограничения списка и сохраняем выбранную сортировку
	@Test
	void searchFiltersAndSortWorkTogether() throws Exception {
		for (int i = 0; i < 11; i++) {
			createManga("other" + i, action);
		}
		long authorId = jdbc.queryForObject("INSERT INTO authors(name) VALUES (?) RETURNING id", Long.class, prefix + "author");
		long low = createManga("МангаА", action, drama);
		long high = createManga("МангаБ", action);
		jdbc.update("UPDATE manga SET status = 'Завершена' WHERE id = ?", high);
		jdbc.update("INSERT INTO manga_authors VALUES (?, ?), (?, ?)", low, authorId, high, authorId);
		collection.setStatus(other, low, mangalog.model.ReadingStatus.PLANNED);
		collection.setStatus(other, high, mangalog.model.ReadingStatus.PLANNED);
		ratings.save(other, low, 2);
		ratings.save(other, high, 8);
		var ascending = recommendations.find(reader, "манга", action, authorId, "rating_asc").recommendations();
		assertEquals(java.util.List.of(low, high), ascending.stream().map(r -> r.manga().id()).toList());
		var descending = recommendations.find(reader, "МАНГА", action, authorId, "rating").recommendations();
		assertEquals(java.util.List.of(high, low), descending.stream().map(r -> r.manga().id()).toList());
		assertEquals(java.util.List.of(high), recommendations.find(reader, "манга", action, authorId,
				"Завершена", "rating").recommendations().stream().map(r -> r.manga().id()).toList());
		mvc.perform(get("/recommendations").with(user(reader))
				.param("q", "манга").param("genreId", String.valueOf(action))
				.param("authorId", String.valueOf(authorId)).param("sort", "rating_asc"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString(prefix + "МангаА")))
				.andExpect(content().string(containsString("Сортировка:")));
	}

	// Исключаем все статусы коллекции, а также мангу без подходящих жанров
	@Test
	void excludesWholeCollectionAndNonMatchingManga() {
		for (var status : mangalog.model.ReadingStatus.values()) {
			collection.setStatus(reader, createManga(status.name(), action), status);
		}
		createManga("noGenres");
		long expected = createManga("new", drama);
		var result = recommendations.find(reader).recommendations();
		assertEquals(1, result.size());
		assertEquals(expected, result.get(0).manga().id());
	}

	// При одинаковом весе используем рейтинг, но вес остаётся первым критерием
	@Test
	void sortsByWeightThenRating() {
		long highWeight = createManga("both", action, drama);
		long lowRating = createManga("low", action);
		long highRating = createManga("high", action);
		long noRating = createManga("unrated", action);
		collection.setStatus(other, highWeight, mangalog.model.ReadingStatus.PLANNED);
		collection.setStatus(other, lowRating, mangalog.model.ReadingStatus.PLANNED);
		collection.setStatus(other, highRating, mangalog.model.ReadingStatus.PLANNED);
		ratings.save(other, highWeight, 1);
		ratings.save(other, lowRating, 5);
		ratings.save(other, highRating, 9);
		var result = recommendations.find(reader).recommendations();
		assertEquals(java.util.List.of(highWeight, highRating, lowRating, noRating), result.stream().map(r -> r.manga().id()).toList());
		assertEquals(new BigDecimal("9.0"), result.get(1).manga().averageRating());
		assertEquals(1, result.get(1).manga().ratingCount());
	}

	@Test
	void unratedCandidatesKeepRelevanceOrderWhenSortingByRating() {
		for (int i = 0; i < 12; i++) {
			createManga("candidate" + i, action);
		}
		createManga("strong", action, drama);
		var expected = recommendations.find(reader).recommendations().stream().map(r -> r.manga().id()).toList();
		assertEquals(10, expected.size());
		assertEquals(expected, recommendations.find(reader, "", null, null, "rating")
				.recommendations().stream().map(r -> r.manga().id()).toList());
		assertEquals(expected, recommendations.find(reader, "", null, null, "rating_asc")
				.recommendations().stream().map(r -> r.manga().id()).toList());
	}

	// Ограничение применяем после сортировки, поэтому поздно добавленная сильная рекомендация остаётся
	@Test
	void limitsToFirstTen() {
		for (int i = 0; i < 12; i++) {
			createManga("candidate" + i, drama);
		}
		long strongest = createManga("strong", action, drama);
		var result = recommendations.find(reader).recommendations();
		assertEquals(10, result.size());
		assertEquals(strongest, result.get(0).manga().id());
	}

	// Без любимого и без новых кандидатов показываем разные сообщения
	@Test
	void emptyStatesHaveRequiredMessages() throws Exception {
		mvc.perform(get("/recommendations"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Войдите или зарегистрируйтесь, чтобы получать рекомендации")));
		assertEquals("Отметьте любимую мангу, чтобы получать рекомендации", recommendations.find(other).message());
		assertEquals("Новых рекомендаций по вашим жанрам пока нет", recommendations.find(reader).message());
		mvc.perform(get("/recommendations").with(user(other)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Отметьте любимую мангу, чтобы получать рекомендации")));
		mvc.perform(get("/recommendations").with(user(reader)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Новых рекомендаций по вашим жанрам пока нет")));
		long withoutGenres = createManga("favoriteWithoutGenres");
		favorite(other, withoutGenres, mangalog.model.ReadingStatus.READING);
		assertEquals("Новых рекомендаций по вашим жанрам пока нет", recommendations.find(other).message());
	}

	// Коллекция одного читателя не исключает кандидата из рекомендаций другого
	@Test
	void usersHaveIndependentRecommendations() {
		long candidate = createManga("candidate", drama);
		favorite(other, candidate, mangalog.model.ReadingStatus.COMPLETED);
		assertEquals(candidate, recommendations.find(reader).recommendations().get(0).manga().id());
		assertEquals(first, recommendations.find(other).recommendations().get(0).manga().id());
		assertEquals(1L, repository.weights(other).get(drama));
	}
	// Измеряем расчёт на большом каталоге, не включая в замер подготовку данных и интерфейс
	@Test
	@org.springframework.transaction.annotation.Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
	void calculatesForTwentyConcurrentReadersInLargeCatalog() throws Exception {
		var pool = java.util.concurrent.Executors.newFixedThreadPool(20);
		try {
			jdbc.update("INSERT INTO manga(title, release_year, status) SELECT ? || n, 2024, 'Выходит' FROM generate_series(1,10000) n", prefix + "bulk");
			jdbc.update("INSERT INTO manga_genres SELECT id, ? FROM manga WHERE starts_with(title, ?)", drama, prefix + "bulk");
			jdbc.update("INSERT INTO users(username,password_hash) SELECT ? || n, 'test' FROM generate_series(1,1000) n", prefix + "load");
			jdbc.update("INSERT INTO user_collection(user_id,manga_id,reading_status,favorite) SELECT id, ?, 'PLANNED', true FROM users WHERE starts_with(username, ?)", first, prefix + "load");
			var start = new java.util.concurrent.CountDownLatch(1);
			java.util.List<java.util.concurrent.Future<Long>> tasks = new java.util.ArrayList<>();
			for (int i = 1; i <= 20; i++) {
				String username = prefix + "load" + i;
				tasks.add(pool.submit(() -> {
					start.await();
					long before = System.nanoTime();
					assertEquals(10, recommendations.find(username).recommendations().size());
					return (System.nanoTime() - before) / 1_000_000;
				}));
			}
			start.countDown();
			long maximum = 0;
			for (var task : tasks) {
				maximum = Math.max(maximum, task.get(15, java.util.concurrent.TimeUnit.SECONDS));
			}
			System.out.println("Recommendation calculation, 10000 titles, 1000 readers, 20 concurrent requests: max " + maximum + " ms");
			assertTrue(maximum < 3000, "Расчёт рекомендаций занял больше 3 секунд: " + maximum);
		} finally {
			pool.shutdownNow();
			pool.awaitTermination(15, java.util.concurrent.TimeUnit.SECONDS);
			// Этот сценарий не откатывается транзакцией, поэтому удаляем только свои данные
			jdbc.update("DELETE FROM users WHERE starts_with(username, ?)", prefix);
			jdbc.update("DELETE FROM manga WHERE starts_with(title, ?)", prefix);
			jdbc.update("DELETE FROM genres WHERE starts_with(name, ?)", prefix);
		}
	}

}
