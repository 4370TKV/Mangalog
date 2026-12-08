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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Используем отдельную PostgreSQL и откатываем изменения после каждого теста
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/mangalog_test")
class RatingIntegrationTest {
	@Autowired private RatingService ratings;
	@Autowired private MangaService manga;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private MockMvc mvc;
	private String reader;
	private String other;
	private String prefix;
	private long first;
	private long second;
	private long empty;

	// Свои пользователи и названия позволяют запускать сценарии независимо от наполнения базы
	@BeforeEach
	void prepare() {
		prefix = "rating_" + UUID.randomUUID().toString().substring(0, 8);
		reader = prefix + "a";
		other = prefix + "b";
		jdbc.update("INSERT INTO users(username,password_hash) VALUES (?, 'test'), (?, 'test')", reader, other);
		first = createManga(prefix + "A");
		second = createManga(prefix + "B");
		empty = createManga(prefix + "C");
	}

	// Возвращаем номер новой манги без добавления в чью-либо коллекцию
	private long createManga(String title) {
		return jdbc.queryForObject("INSERT INTO manga(title,release_year,status) VALUES (?,2024,'Выходит') RETURNING id", Long.class, title);
	}

	// Проверяем каждое допустимое число и отсутствие дубликатов при повторной оценке
	@Test
	void scoresReplaceOneRecordWithoutCollection() {
		for (int score = 1; score <= 10; score++) {
			assertTrue(ratings.save(reader, first, score));
			assertEquals(score, ratings.find(reader, first).score());
		}
		assertEquals(1L, jdbc.queryForObject("SELECT COUNT(*) FROM manga_ratings WHERE manga_id = ?", Long.class, first));
		assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM user_collection WHERE manga_id = ?", Long.class, first));
	}

	// Запрещаем значения вне шкалы, не меняя сохранённую оценку
	@Test
	void invalidScoresAreRejected() throws Exception {
		ratings.save(reader, first, 5);
		for (int score : new int[]{-1, 0, 11}) {
			assertThrows(IllegalArgumentException.class, () -> ratings.save(reader, first, score));
			mvc.perform(post("/ratings/" + first).with(user(reader)).with(csrf()).param("score", "" + score))
					.andExpect(status().isBadRequest());
		}
		mvc.perform(post("/ratings/" + first).with(user(reader)).with(csrf()).param("score", "2.5"))
				.andExpect(status().isBadRequest());
		assertEquals(5, ratings.find(reader, first).score());
	}

	// Подмена полей владельца не позволяет изменить или удалить чужую оценку
	@Test
	void ownerComesFromSession() throws Exception {
		ratings.save(reader, first, 9);
		mvc.perform(post("/ratings/" + first).with(user(other)).with(csrf()).param("score", "3").param("username", reader))
				.andExpect(redirectedUrl("/catalog/" + first));
		assertEquals(9, ratings.find(reader, first).score());
		assertEquals(3, ratings.find(other, first).score());
		mvc.perform(post("/ratings/" + first + "/remove").with(user(other)).with(csrf()).param("username", reader))
				.andExpect(redirectedUrl("/catalog/" + first));
		assertNull(ratings.find(other, first));
		assertEquals(9, ratings.find(reader, first).score());
	}

	// После каждой операции заново читаем рейтинг и число оценок из общего запроса каталога
	@Test
	void averageAndCountStayCurrent() {
		assertRating(null, 0);
		ratings.save(reader, first, 7);
		assertRating("7.0", 1);
		ratings.save(other, first, 8);
		String third = prefix + "c";
		jdbc.update("INSERT INTO users(username,password_hash) VALUES (?, 'test')", third);
		ratings.save(third, first, 8);
		assertRating("7.7", 3);
		ratings.save(reader, first, 9);
		assertRating("8.3", 3);
		ratings.remove(third, first);
		assertRating("8.5", 2);
		ratings.remove(other, first);
		ratings.remove(reader, first);
		ratings.remove(reader, first);
		assertRating(null, 0);
	}

	// Среднее считаем до соединения с авторами и жанрами, чтобы связи не меняли количество оценок
	private void assertRating(String average, long count) {
		Manga item = manga.findById(first).orElseThrow();
		assertEquals(average == null ? null : new BigDecimal(average), item.averageRating());
		assertEquals(count, item.ratingCount());
	}

	// Проверяем оба направления и размещение манги без оценок в конце
	@Test
	void catalogSortsByRating() {
		ratings.save(reader, first, 3);
		ratings.save(reader, second, 9);
		var descending = manga.find(prefix, null, null, "rating");
		assertEquals(second, descending.get(0).id());
		assertEquals(first, descending.get(1).id());
		assertEquals(empty, descending.get(2).id());
		var ascending = manga.find(prefix, null, null, "rating_asc");
		assertEquals(first, ascending.get(0).id());
		assertEquals(second, ascending.get(1).id());
		assertNull(ascending.get(2).averageRating());
	}

	// Гость не может отправлять формы, а вошедшему пользователю нужен CSRF-токен
	@Test
	void guestAndMissingCsrfCannotChangeRatings() throws Exception {
		for (String path : new String[]{"/ratings/" + first, "/ratings/" + first + "/remove"}) {
			mvc.perform(post(path).with(csrf()).param("score", "5")).andExpect(status().is3xxRedirection());
			mvc.perform(post(path).with(user(reader)).param("score", "5")).andExpect(status().isForbidden());
		}
		assertNull(ratings.find(reader, first));
	}

	// Карточка получает личную оценку, а неизвестная манга не создаёт запись
	@Test
	void pageReceivesOwnRatingAndUnknownMangaIsRejected() throws Exception {
		ratings.save(reader, first, 8);
		mvc.perform(get("/catalog/" + first).with(user(reader)))
				.andExpect(status().isOk()).andExpect(model().attribute("userRating", ratings.find(reader, first)));
		mvc.perform(post("/ratings/9223372036854775807").with(user(reader)).with(csrf()).param("score", "8"))
				.andExpect(status().isNotFound());
	}
}
