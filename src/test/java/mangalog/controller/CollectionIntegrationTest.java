package mangalog.controller;

import mangalog.model.Manga;
import mangalog.model.ReadingStatus;
import mangalog.service.CollectionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.springframework.transaction.annotation.Propagation;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Работаем с настоящей PostgreSQL, а тестовые изменения откатываем после каждого сценария
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/mangalog_test")
class CollectionIntegrationTest {
	@Autowired private CollectionService service;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private MockMvc mvc;
	private String reader;
	private String other;
	private long first;
	private long second;
	private long author;
	private long genre;

	// У каждого сценария свои пользователи и произведения, независимо от наполнения базы
	@BeforeEach
	void prepare() {
		String suffix = UUID.randomUUID().toString().substring(0, 8);
		reader = "reader_" + suffix;
		other = "other_" + suffix;
		jdbc.update("INSERT INTO users(username, password_hash) VALUES (?, ?), (?, ?)", reader, "test-hash", other, "test-hash");
		first = jdbc.queryForObject("INSERT INTO manga(title, release_year, status) VALUES (?, 2024, 'Выходит') RETURNING id",
				Long.class, "Ёж_" + suffix);
		second = jdbc.queryForObject("INSERT INTO manga(title, release_year, status) VALUES (?, 2020, 'Завершена') RETURNING id",
				Long.class, "Beta_" + suffix);
		author = jdbc.queryForObject("INSERT INTO authors(name) VALUES (?) RETURNING id", Long.class, "Author_" + suffix);
		genre = jdbc.queryForObject("INSERT INTO genres(name) VALUES (?) RETURNING id", Long.class, "Genre_" + suffix);
		jdbc.update("INSERT INTO manga_authors VALUES (?, ?)", first, author);
		jdbc.update("INSERT INTO manga_genres VALUES (?, ?)", first, genre);
	}

	// Повторная форма меняет статус в одной записи и сохраняет отметку любимого
	@Test
	void statusAndFavoriteSurviveRepeatedRequests() {
		assertTrue(service.setStatus(reader, first, ReadingStatus.PLANNED));
		assertTrue(service.setFavorite(reader, first, true));
		for (ReadingStatus status : ReadingStatus.values()) {
			assertTrue(service.setStatus(reader, first, status));
			assertEquals(status, service.entries(reader).get(first).status());
			assertTrue(service.entries(reader).get(first).favorite());
		}
		assertEquals(1, service.entries(reader).size());
		assertTrue(service.setFavorite(reader, first, false));
		assertFalse(service.entries(reader).get(first).favorite());
	}

	// Любимое требует личную запись, а удаление в одной коллекции не меняет чужую
	@Test
	void usersCannotChangeEachOthersCollections() {
		service.setStatus(reader, first, ReadingStatus.READING);
		service.setFavorite(reader, first, true);
		assertFalse(service.setFavorite(other, first, true));
		service.remove(other, first);
		assertTrue(service.entries(reader).get(first).favorite());
		assertTrue(service.entries(other).isEmpty());
		service.setStatus(other, first, ReadingStatus.DROPPED);
		assertEquals(ReadingStatus.READING, service.entries(reader).get(first).status());
		service.remove(reader, first);
		service.remove(reader, first);
		assertTrue(service.entries(reader).isEmpty());
		assertEquals(0L, service.counts(service.entries(reader)).get("ALL"));
		service.setStatus(reader, first, ReadingStatus.PLANNED);
		assertFalse(service.entries(reader).get(first).favorite());
		assertEquals(ReadingStatus.DROPPED, service.entries(other).get(first).status());
	}

	// Раздел, поиск и оба фильтра должны применяться к одному личному списку
	@Test
	void sectionsSearchAndFiltersWorkTogether() {
		service.setStatus(reader, first, ReadingStatus.READING);
		service.setStatus(reader, second, ReadingStatus.PLANNED);
		service.setFavorite(reader, first, true);
		assertEquals(List.of(first), service.find(reader, "READING", "ёЖ", genre, author).stream().map(Manga::id).toList());
		assertEquals(1, service.find(reader, "FAVORITES", "", null, null).size());
		assertEquals(1, service.find(reader, "PLANNED", "", null, null).size());
		assertEquals(2, service.find(reader, "ALL", "", null, null).size());
		assertTrue(service.find(reader, "PLANNED", "ёЖ", genre, author).isEmpty());
		assertTrue(service.find(other, "ALL", "", null, null).isEmpty());
		assertTrue(service.find(reader, "ALL", "' OR 1=1 --", null, null).isEmpty());
		Map<String, Long> counts = service.counts(service.entries(reader));
		assertEquals(2L, counts.get("ALL"));
		assertEquals(1L, counts.get("FAVORITES"));
		assertEquals(1L, counts.get("READING"));
		assertEquals(0L, counts.get("COMPLETED"));
	}

	@Test
	void filtersCollectionByMangaReleaseStatus() throws Exception {
		service.setStatus(reader, first, ReadingStatus.READING);
		service.setStatus(reader, second, ReadingStatus.READING);
		mvc.perform(get("/collection").with(user(reader)).param("section", "READING")
				.param("status", "Завершена"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Beta_")))
				.andExpect(content().string(not(containsString("Ёж_"))));
	}

	// Внешние ключи удаляют связи коллекции при удалении манги или пользователя
	@Test
	void databaseDeletesDependentEntries() {
		service.setStatus(reader, first, ReadingStatus.READING);
		jdbc.update("DELETE FROM manga WHERE id = ?", first);
		assertTrue(service.entries(reader).isEmpty());
		service.setStatus(reader, second, ReadingStatus.PLANNED);
		jdbc.update("DELETE FROM users WHERE username = ?", reader);
		assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM user_collection WHERE manga_id = ?", Integer.class, second));
	}

	// Проверяем неизвестные значения и защиту ограничений самой базы
	@Test
	void invalidInputIsRejected() {
		assertFalse(service.setStatus(reader, Long.MAX_VALUE, ReadingStatus.PLANNED));
		assertThrows(IllegalArgumentException.class, () -> service.setStatus(reader, 0, ReadingStatus.READING));
		assertThrows(IllegalArgumentException.class, () -> service.setStatus(reader, first, null));
		assertThrows(IllegalArgumentException.class, () -> service.find(reader, "unknown", "", null, null));
		assertThrows(IllegalArgumentException.class, () -> service.find(reader, "ALL", "", -1L, null));
		assertThrows(IllegalArgumentException.class, () -> service.find(null, "ALL", "", null, null));
	}

	// Проверяем переход гостя на форму и передачу сообщения в модель для шаблона
	@Test
	void guestIsSentToLogin() throws Exception {
		mvc.perform(get("/collection"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Войдите или зарегистрируйтесь, чтобы вести коллекцию")));
		mvc.perform(post("/collection/" + first + "/status").with(csrf()).param("status", "READING"))
				.andExpect(status().is3xxRedirection());
	}

	// Пустой раздел и поиск без совпадений используют одно сообщение
	@Test
	void emptySectionAndSearchHaveSameMessage() throws Exception {
		service.setStatus(reader, first, ReadingStatus.READING);
		mvc.perform(get("/collection").with(user(reader)).param("section", "PLANNED"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Манга в данном разделе не найдена")))
				.andExpect(content().string(not(containsString("У вас пока нет манги в данном разделе"))));
		mvc.perform(get("/collection").with(user(reader)).param("section", "READING").param("q", "no_match"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Манга в данном разделе не найдена")));
	}

	// POST требует вход и CSRF, а владелец определяется авторизацией даже при лишнем поле user
	@Test
	void formsChangeOnlyAuthenticatedUsersData() throws Exception {
		mvc.perform(post("/collection/" + first + "/status").with(user(reader)).param("status", "READING"))
				.andExpect(status().isForbidden());
		mvc.perform(post("/collection/" + first + "/status").with(user(reader)).with(csrf())
						.param("status", "READING").param("username", other))
				.andExpect(redirectedUrl("/catalog/" + first));
		mvc.perform(post("/collection/" + first + "/favorite").with(user(reader)).with(csrf()).param("favorite", "true"))
				.andExpect(redirectedUrl("/catalog/" + first));
		assertTrue(service.entries(other).isEmpty());
		mvc.perform(get("/collection").with(user(reader)).param("section", "READING").param("q", "ёЖ"))
				.andExpect(status().isOk()).andExpect(model().attribute("collectionEmpty", false))
				.andExpect(model().attributeExists("mangaList", "sectionCounts", "collectionEntries"));
		mvc.perform(get("/catalog").with(user(reader)))
				.andExpect(model().attribute("collectionEntries", service.entries(reader)));
		mvc.perform(get("/catalog/" + first).with(user(reader)))
				.andExpect(model().attribute("collectionEntry", service.entries(reader).get(first)));
		mvc.perform(post("/collection/" + first + "/remove").with(user(reader)).with(csrf()))
				.andExpect(redirectedUrl("/catalog/" + first));
		mvc.perform(get("/collection").with(user(reader)))
				.andExpect(model().attribute("collectionEmpty", true));
	}

	// Ошибки формы не должны превращаться в ошибку сервера или создавать запись
	@Test
	void invalidFormsDoNotCreateEntries() throws Exception {
		mvc.perform(post("/collection/" + first + "/favorite").with(user(reader)).with(csrf()).param("favorite", "true"))
				.andExpect(status().isConflict());
		mvc.perform(post("/collection/" + first + "/status").with(user(reader)).with(csrf()).param("status", "INVALID"))
				.andExpect(status().isBadRequest());
		mvc.perform(post("/collection/" + first + "/status").with(user(reader)).with(csrf()))
				.andExpect(status().isBadRequest());
		mvc.perform(post("/collection/" + Long.MAX_VALUE + "/status").with(user(reader)).with(csrf()).param("status", "READING"))
				.andExpect(status().isNotFound());
		mvc.perform(get("/collection").with(user(reader)).param("section", "invalid")).andExpect(status().isBadRequest());
		assertTrue(service.entries(reader).isEmpty());
	}

	// Два запроса меняют одну запись, а уникальный ключ и UPDATE сохраняют любимое
	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void simultaneousStatusChangesKeepOneEntry() throws Exception {
		try {
			service.setStatus(reader, first, ReadingStatus.PLANNED);
			service.setFavorite(reader, first, true);
			CountDownLatch start = new CountDownLatch(1);
			// Оба потока ждут общего сигнала и выполняют отдельные запросы к PostgreSQL
			try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
				Future<Boolean> reading = executor.submit(() -> {
					start.await();
					return service.setStatus(reader, first, ReadingStatus.READING);
				});
				Future<Boolean> completed = executor.submit(() -> {
					start.await();
					return service.setStatus(reader, first, ReadingStatus.COMPLETED);
				});
				start.countDown();
				assertTrue(reading.get(10, TimeUnit.SECONDS));
				assertTrue(completed.get(10, TimeUnit.SECONDS));
			}
			assertEquals(1, service.entries(reader).size());
			assertTrue(service.entries(reader).get(first).favorite());
		} finally {
			// Этот сценарий работает без отката транзакции, поэтому удаляем только свои записи
			jdbc.update("DELETE FROM manga WHERE id IN (?, ?)", first, second);
			jdbc.update("DELETE FROM users WHERE username IN (?, ?)", reader, other);
			jdbc.update("DELETE FROM authors WHERE id = ?", author);
			jdbc.update("DELETE FROM genres WHERE id = ?", genre);
		}
	}
}
