package mangalog.service;

import mangalog.model.Manga;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

// Транзакция откатывает тестовые записи после каждого сценария
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/mangalog_test")
@SpringBootTest
@Transactional
class MangaServiceTest {
	@Autowired private MangaService service;
	@Autowired private JdbcTemplate jdbc;
	private long first;
	private long author;
	private long genre;

	@BeforeEach
	void prepareCatalog() {
		// Внутри этой транзакции каталог начинается с двух известных произведений
		jdbc.update("DELETE FROM manga");
		first = jdbc.queryForObject("INSERT INTO manga(title, release_year, status) VALUES ('Alpha_%', 2000, 'Выходит') RETURNING id", Long.class);
		long second = jdbc.queryForObject("INSERT INTO manga(title, release_year, status) VALUES ('Beta', 2020, 'Завершена') RETURNING id", Long.class);
		author = jdbc.queryForObject("INSERT INTO authors(name) VALUES ('TestAuthor' || nextval('authors_id_seq')) RETURNING id", Long.class);
		genre = jdbc.queryForObject("INSERT INTO genres(name) VALUES ('TestGenre' || nextval('genres_id_seq')) RETURNING id", Long.class);
		jdbc.update("INSERT INTO manga_authors VALUES (?, ?), (?, ?)", first, author, second, author);
		jdbc.update("INSERT INTO manga_genres VALUES (?, ?)", first, genre);
	}

	// Полный каталог отсортирован по названию, поиск находит полное и частичное название
	@Test
	void titleSearch() {
		assertEquals(2, service.find("", null, null, "title").size());
		assertEquals(first, service.find("Alpha_%", null, null, "title").getFirst().id());
		assertEquals(1, service.find("LPH", null, null, "title").size());
		assertEquals(1, service.find("_%", null, null, "title").size());
		assertTrue(service.find("'", null, null, "title").isEmpty());
	}

	// Кириллица, включая Ё, должна находиться в любом регистре, в том числе при локали C.
	@Test
	void cyrillicSearchIgnoresCase() {
		long id = jdbc.queryForObject("INSERT INTO manga(title, release_year, status) VALUES ('Ёж и Спираль', 1998, 'Завершена') RETURNING id", Long.class);
		jdbc.update("INSERT INTO manga_authors VALUES (?, ?)", id, author);
		jdbc.update("INSERT INTO manga_genres VALUES (?, ?)", id, genre);
		for (String query : List.of("ёж", "ЁЖ", "ёЖ", "спираль", "СПИРАЛЬ", "СпИрАлЬ")) {
			List<Manga> result = service.find(query, genre, author, "title");
			assertEquals(List.of(id), result.stream().map(Manga::id).toList(), query);
		}
	}

	@Test
	void sortingDirections() {
		assertEquals("Alpha_%", service.find("", null, null, "title").getFirst().title());
		assertEquals("Beta", service.find("", null, null, "title_desc").getFirst().title());
		assertEquals(2020, service.find("", null, null, "year").getFirst().releaseYear());
		assertEquals(2000, service.find("", null, null, "year_asc").getFirst().releaseYear());
		// У всех произведений пока нет оценок: оба направления рейтинга дают одинаковый список.
		assertEquals(service.find("", null, null, "rating"), service.find("", null, null, "rating_asc"));
	}

	// Пустой каталог и поиск без совпадений возвращают пустой список
	@Test
	void emptyCatalog() {
		jdbc.update("DELETE FROM manga");
		assertTrue(service.find("", null, null, "title").isEmpty());
		// Автор остаётся в справочнике после удаления его произведений
		assertEquals(author, service.findAuthorById(author).orElseThrow().id());
		// Для сравнения берём id, которого в тестовой базе нет, и проверяем, что сервис вернул пустой результат
		assertTrue(service.findAuthorById(Long.MAX_VALUE).isEmpty());
	}

	// Каждый фильтр действует отдельно и вместе с остальными условиями
	@Test
	void filtersWorkTogether() {
		assertEquals(2, service.find("", null, author, "title").size());
		assertEquals(1, service.find("", genre, null, "title").size());
		assertEquals(first, service.find("Al", genre, author, "title").getFirst().id());
		assertTrue(service.find("Beta", genre, author, "title").isEmpty());
		assertTrue(service.find("Alpha", genre, Long.MAX_VALUE, "title").isEmpty());
	}

	// У записей без оценок при сортировке по рейтингу решает название
	@Test
	void sortingAndRatings() {
		assertEquals("Beta", service.find("", null, null, "year").getFirst().title());
		assertEquals(first, service.find("", null, null, "title").getFirst().id());
		List<Manga> result = service.find("", null, null, "rating");
		assertEquals(first, result.getFirst().id());
		assertNull(result.getFirst().averageRating());
		assertEquals(0, result.getFirst().ratingCount());
		assertTrue(service.findById(Long.MAX_VALUE).isEmpty());
	}

	// Фильтры не обрезают список соавторов и жанров произведения
	@Test
	void keepsAllAuthorsAndGenres() {
		long otherAuthor = jdbc.queryForObject("INSERT INTO authors(name) VALUES ('Other' || nextval('authors_id_seq')) RETURNING id", Long.class);
		long otherGenre = jdbc.queryForObject("INSERT INTO genres(name) VALUES ('Other' || nextval('genres_id_seq')) RETURNING id", Long.class);
		jdbc.update("INSERT INTO manga_authors VALUES (?, ?)", first, otherAuthor);
		jdbc.update("INSERT INTO manga_genres VALUES (?, ?)", first, otherGenre);
		Manga manga = service.find("", genre, author, "title").getFirst();
		assertEquals(2, manga.authors().size());
		assertEquals(2, manga.genres().size());
		assertEquals(manga, service.findById(first).orElseThrow());
	}

	// PostgreSQL отклоняет повтор одной и той же связи
	@Test
	void duplicateAuthorLink() {
		assertThrows(org.springframework.dao.DuplicateKeyException.class,
				() -> jdbc.update("INSERT INTO manga_authors VALUES (?, ?)", first, author));
	}

	// Сервис отклоняет неизвестную сортировку и номера, которых не бывает у записей
	@Test
	void invalidParameters() {
		assertThrows(IllegalArgumentException.class, () -> service.find("", null, null, "wrong"));
		assertThrows(IllegalArgumentException.class, () -> service.find("", 0L, null, "title"));
		assertThrows(IllegalArgumentException.class, () -> service.findById(-1));
	}
}
