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
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Отбор десятки рекомендаций и порядок произведений при равных весах
@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser(roles="ADMIN")
@EnabledIfEnvironmentVariable(named="DB_URL", matches="jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/mangalog_test")
class RecommendationSelectionIntegrationTest {
	@Autowired private JdbcTemplate jdbc;
	@Autowired private UserRepository userRepository;
	@Autowired private PasswordEncoder encoder;
	@Autowired private CollectionService collection;
	@Autowired private RatingService ratings;
	@Autowired private MangaService manga;
	@Autowired private RecommendationService recommendations;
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

	// Сортировки меняют порядок, но не состав десятки; фильтр действует раньше отбора
	@Test
	void recommendationsSelectTopTenBeforePresentationSort() {
		collection.setStatus(reader,first,ReadingStatus.COMPLETED);
		collection.setFavorite(reader,first,true);
		List<Long> all=new ArrayList<>();
		for(int i=0;i<14;i++) {
			long id=createManga("Candidate"+(char)('Z'-i),2000+i);
			all.add(id);
			if(i<12) {
				collection.setStatus(other,id,ReadingStatus.PLANNED);
				ratings.save(other,id,1+i%10);
			}
		}
		var expected=recommendations.find(reader).recommendations().stream().map(r->r.manga().id()).toList();
		assertEquals(10,expected.size());
		for(String sort:List.of("weight","title","title_desc","year","year_asc","rating","rating_asc")) {
			var items=recommendations.find(reader,"",null,null,"",sort).recommendations();
			assertEquals(new HashSet<>(expected),new HashSet<>(items.stream().map(r->r.manga().id()).toList()));
		}
		long excluded=all.stream().filter(id->!expected.contains(id)).findFirst().orElseThrow();
		String query=manga.findById(excluded).orElseThrow().title();
		assertEquals(excluded,recommendations.find(reader,query,null,null,"", "title").recommendations().get(0).manga().id());
	}

	// Равные веса сравниваются по рейтингу, затем id; обычная коллекция не увеличивает вес
	@Test
	void recommendationTieBreaksAndEmptyStates() {
		assertEquals("Отметьте любимую мангу, чтобы получать рекомендации",recommendations.find(reader).message());
		collection.setStatus(reader,first,ReadingStatus.DROPPED);
		collection.setFavorite(reader,first,true);
		assertEquals("Новых рекомендаций по вашим жанрам пока нет",recommendations.find(reader).message());
		long a=createManga("TieA",2020);
		long b=createManga("TieB",2020);
		long unrated=createManga("Unrated",2020);
		collection.setStatus(other,a,ReadingStatus.PLANNED);
		collection.setStatus(other,b,ReadingStatus.PLANNED);
		ratings.save(other,a,8);
		ratings.save(other,b,8);
		assertEquals(List.of(a,b,unrated),recommendations.find(reader).recommendations().stream().map(r->r.manga().id()).toList());
		assertEquals("Манга по вашему запросу не найдена. Измените запрос или сбросьте фильтры",recommendations.find(reader,"not_found",null,null,"","weight").message());
		collection.setStatus(reader,a,ReadingStatus.READING);
		assertEquals(1,recommendations.find(reader).recommendations().get(0).weight());
		for(String sort:List.of("rating","rating_asc")) {
			var items=recommendations.find(reader,"",null,null,"",sort).recommendations();
			assertEquals(unrated,items.get(items.size()-1).manga().id());
		}
	}
}
