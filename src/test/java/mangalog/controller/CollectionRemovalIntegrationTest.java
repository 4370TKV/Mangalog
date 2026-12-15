package mangalog.controller;

import mangalog.service.*;
import mangalog.repository.*;
import mangalog.model.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import java.util.*;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Удаление личной записи вместе с оценкой и откат при ошибке
@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser(roles="ADMIN")
@EnabledIfEnvironmentVariable(named="DB_URL", matches="jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/mangalog_test")
class CollectionRemovalIntegrationTest {
	@Autowired private JdbcTemplate jdbc;
	@Autowired private UserRepository userRepository;
	@Autowired private PasswordEncoder encoder;
	@Autowired private CollectionService collection;
	@Autowired private RatingService ratings;
	@Autowired private MangaService manga;
	@Autowired private MangaRepository mangaRepository;
	@Autowired private AuthorRepository authors;
	@Autowired private GenreRepository genres;
	private String prefix;
	private String reader;
	private String other;
	private long first;
	private long genre;
	private long author;

	@BeforeEach
	void prepare() {
		prefix="test_"+UUID.randomUUID().toString().substring(0,8);
		reader=prefix+"r";
		other=prefix+"o";
		userRepository.save(reader,encoder.encode("password"));
		userRepository.save(other,encoder.encode("password"));
		genre=genres.add(prefix+"Drama");
		author=authors.add(prefix+"Author");
		first=createManga("First",2020);
	}

	// Удаляем только данные с уникальным префиксом этого сценария
	@AfterEach
	void cleanup() {
		jdbc.update("DELETE FROM manga WHERE starts_with(lower(title),?)",prefix);
		jdbc.update("DELETE FROM users WHERE starts_with(username,?)",prefix);
		jdbc.update("DELETE FROM authors WHERE starts_with(lower(name),?)",prefix);
		jdbc.update("DELETE FROM genres WHERE starts_with(lower(name),?)",prefix);
	}

	private long createManga(String suffix,int year) {
		long id=mangaRepository.add(prefix+suffix,"",year,"Выходит");
		mangaRepository.replaceLinks(id,List.of(author),List.of(genre));
		return id;
	}

	// После удаления остаются только чужие оценки, повторное добавление не восстанавливает личные данные
	@Test
	void collectionRemovalDeletesOwnRatingAndFavorite() {
		collection.setStatus(reader,first,ReadingStatus.READING);
		collection.setFavorite(reader,first,true);
		collection.setStatus(other,first,ReadingStatus.PLANNED);
		ratings.save(reader,first,2);
		ratings.save(other,first,8);
		assertEquals(new BigDecimal("5.0"),manga.findById(first).orElseThrow().averageRating());
		collection.remove(reader,first);
		assertFalse(collection.entries(reader).containsKey(first));
		assertNull(ratings.find(reader,first));
		assertEquals(8,ratings.find(other,first).score());
		assertEquals(1,manga.findById(first).orElseThrow().ratingCount());
		assertEquals(new BigDecimal("8.0"),manga.findById(first).orElseThrow().averageRating());
		collection.setStatus(reader,first,ReadingStatus.PLANNED);
		assertFalse(collection.entries(reader).get(first).favorite());
		assertNull(ratings.find(reader,first));
		collection.remove(reader,first);
		collection.remove(other,first);
		assertNull(manga.findById(first).orElseThrow().averageRating());
		assertEquals(0,manga.findById(first).orElseThrow().ratingCount());
	}

	// Искусственная ошибка второго DELETE обязана откатить уже удалённую оценку
	@Test
	void failedCollectionDeleteRollsBackRating() {
		collection.setStatus(reader,first,ReadingStatus.READING);
		collection.setFavorite(reader,first,true);
		ratings.save(reader,first,7);
		String trigger=prefix+"_fail";
		long userId=userRepository.findByUsername(reader).getId();
		jdbc.execute("CREATE FUNCTION "+trigger+"() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF OLD.user_id="+userId+" THEN RAISE EXCEPTION 'test rollback'; END IF; RETURN OLD; END $$");
		try {
			jdbc.execute("CREATE TRIGGER "+trigger+" BEFORE DELETE ON user_collection FOR EACH ROW EXECUTE FUNCTION "+trigger+"()");
			assertThrows(org.springframework.dao.DataAccessException.class,()->collection.remove(reader,first));
			assertTrue(collection.entries(reader).get(first).favorite());
			assertEquals(7,ratings.find(reader,first).score());
		} finally {
			jdbc.execute("DROP TRIGGER IF EXISTS "+trigger+" ON user_collection");
			jdbc.execute("DROP FUNCTION "+trigger+"()");
		}
	}
}
