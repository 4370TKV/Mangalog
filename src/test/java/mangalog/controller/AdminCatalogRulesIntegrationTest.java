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
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Уникальность каталога, год выпуска, миграция и формы страниц
@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser(roles="ADMIN")
@EnabledIfEnvironmentVariable(named="DB_URL", matches="jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/mangalog_test")
class AdminCatalogRulesIntegrationTest {
	@Autowired private JdbcTemplate jdbc;
	@Autowired private MockMvc mvc;
	@Autowired private UserRepository userRepository;
	@Autowired private PasswordEncoder encoder;
	@Autowired private CollectionService collection;
	@Autowired private MangaService manga;
	@Autowired private RecommendationService recommendations;
	@Autowired private AdminCatalogService admin;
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


	private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder mangaForm(String path,String year) {
		return post(path).with(csrf()).param("title",prefix+"Form").param("description","Черновик")
				.param("releaseYear",year).param("status","Выходит").param("authorIds",""+author).param("genreIds",""+genre);
	}
	// Обход сервисов всё равно не позволяет записать дубликаты с иным регистром или пробелами
	@Test
	void databaseUniqueKeysAndDisplaySpelling() throws Exception {
		for(String table:List.of("manga","authors","genres")) {
			String column=table.equals("manga")?"title":"name";
			for(String word:List.of("Naruto","Наруто")) {
				String name=prefix+word;
				long id=table.equals("manga")?mangaRepository.add(" "+name+" ","",2020,"Выходит"):
						table.equals("authors")?authors.add(" "+name+" "):genres.add(" "+name+" ");
				assertEquals(name,jdbc.queryForObject("SELECT "+column+" FROM "+table+" WHERE id=?",String.class,id));
				if(table.equals("manga")) assertThrows(org.springframework.dao.DuplicateKeyException.class,()->mangaRepository.add(" "+name.toLowerCase(Locale.ROOT)+" ","",2020,"Выходит"));
				else assertThrows(org.springframework.dao.DuplicateKeyException.class,()->jdbc.update("INSERT INTO "+table+"(name) VALUES (?)"," "+name.toLowerCase(Locale.ROOT)+" "));
				jdbc.update("UPDATE "+table+" SET "+column+"=? WHERE id=?",name.toUpperCase(Locale.ROOT),id);
				jdbc.update("UPDATE "+table+" SET "+column+"=? WHERE id=?",name.toUpperCase(Locale.ROOT),id);
				long another=table.equals("manga")?createManga(word+"Other",2020):table.equals("authors")?authors.add(prefix+word+"Other"):genres.add(prefix+word+"Other");
				assertThrows(org.springframework.dao.DuplicateKeyException.class,()->jdbc.update("UPDATE "+table+" SET "+column+"=? WHERE id=?",name,another));
			}
		}
		mvc.perform(post("/admin/genres").with(csrf()).param("name"," "+(prefix+"Drama").toUpperCase(Locale.ROOT)+" "))
				.andExpect(flash().attribute("adminError","Такой жанр уже есть"));
		mvc.perform(post("/admin/authors").with(csrf()).param("name"," "+(prefix+"Author").toUpperCase(Locale.ROOT)+" "))
				.andExpect(flash().attribute("adminError","Такой автор уже есть"));
		mvc.perform(post("/admin/manga").with(csrf()).param("title",prefix+"First").param("releaseYear","2020").param("status","Выходит").param("authorIds",""+author).param("genreIds",""+genre))
				.andExpect(status().isOk());
	}

	// Границы и некорректный ввод проверяем прямыми запросами, минуя браузерные ограничения
	@Test
	void yearValidationAndFormPreservation() throws Exception {
		int current=admin.currentYear();
		for(String invalid:List.of("1899",""+(current+1),"abc","2020.5","")) {
			for(String path:List.of("/admin/manga","/admin/manga/"+first)) {
				mvc.perform(mangaForm(path,invalid)).andExpect(status().isOk())
						.andExpect(view().name("admin/manga-form"))
						.andExpect(content().string(containsString("Черновик")));
				assertEquals(2020,manga.findById(first).orElseThrow().releaseYear());
				assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM manga WHERE title=?",Long.class,prefix+"Form"));
			}
		}
		mvc.perform(get("/admin/manga/new")).andExpect(content().string(containsString("min=\"1900\"")))
				.andExpect(content().string(containsString("max=\""+current+"\"")));
		for(int valid:new int[]{1900,current}) {
			mvc.perform(mangaForm("/admin/manga/"+first,""+valid)).andExpect(status().is3xxRedirection());
			assertEquals(valid,manga.findById(first).orElseThrow().releaseYear());
		}
		for(String invalid:List.of("1899",""+(current+1),"abc","2020.5")) {
			mvc.perform(get("/admin/manga").param("year",invalid)).andExpect(status().isOk())
					.andExpect(model().attributeExists("yearError")).andExpect(model().attribute("year",invalid));
		}
		mvc.perform(get("/admin/manga")).andExpect(status().isOk());
		// Управляемые часы проверяют смену календарного года без ожидания 1 января
		var service=new AdminCatalogService(mangaRepository,authors,genres,Clock.fixed(Instant.parse("2031-01-01T00:00:00Z"),ZoneOffset.UTC));
		assertTrue(service.validYear(2031));
		assertFalse(service.validYear(2032));
		assertEquals("Укажите год выпуска от 1900 до 2031",service.yearMessage());
	}

	// При сохранении ошибка года появляется под полем, карточка в базе не меняется
	@Test
	void saveShowsYearErrorUnderField() throws Exception {
		int currentYear=admin.currentYear();
		String rangeMessage=admin.yearMessage();
		for(String year:List.of("1899", ""+(currentYear+1), "abc", "2020.5", "")) {
			String message=year.isEmpty()?"Заполните поле “Год выпуска”":
					year.equals("abc") || year.equals("2020.5")?"Введите корректное значение":rangeMessage;
			mvc.perform(mangaForm("/admin/manga/"+first,year))
					.andExpect(status().isOk()).andExpect(view().name("admin/manga-form"))
					.andExpect(model().attribute("fieldErrors",Map.of("releaseYear",message)))
					.andExpect(content().string(containsString(message)))
					.andExpect(content().string(containsString("Черновик")));
			assertEquals(2020,manga.findById(first).orElseThrow().releaseYear());
		}
		assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM manga WHERE title=?",Long.class,prefix+"Form"));
	}

	// Поиск и выбор справочников работают даже с некорректным годом и сохраняют его ввод
	@Test
	void pickersDoNotValidateYear() throws Exception {
		for(String action:List.of("authorQuery","genreQuery","confirmSelection","clearSelection")) {
			mvc.perform(mangaForm("/admin/manga/preview","abc").param(action,"genres"))
					.andExpect(status().isOk()).andExpect(model().attributeDoesNotExist("fieldErrors"))
					.andExpect(model().attribute("releaseYearInput","abc"))
					.andExpect(content().string(containsString("value=\"abc\"")))
					.andExpect(content().string(containsString("Черновик")));
		}
		// Всплывающую проверку браузера отключаем, отдельной кнопки года больше нет
		mvc.perform(get("/admin/manga/new"))
				.andExpect(content().string(not(containsString("name=\"confirmYear\""))))
				.andExpect(content().string(containsString("class=\"manga-editor\" novalidate")))
				.andExpect(content().string(containsString("formnovalidate")))
				.andExpect(content().string(not(containsString("<script"))));
	}

	// Применяем миграции в отдельной временной схеме, без изменения рабочих записей
	@Test
	void migrationStopsOnExistingDuplicates() {
		String schema=prefix+"_migration";
		String url=System.getenv("DB_URL");
		String dbUser=System.getenv("DB_USER")==null?"mangalog":System.getenv("DB_USER");
		String dbPassword=System.getenv("DB_PASSWORD");
		var source=new org.springframework.jdbc.datasource.SingleConnectionDataSource(url,dbUser,dbPassword,true);
		var isolated=new JdbcTemplate(source);
		try {
			org.flywaydb.core.Flyway.configure().dataSource(url,dbUser,dbPassword).schemas(schema).defaultSchema(schema).target("6").load().migrate();
			isolated.execute("SET search_path TO "+schema);
			isolated.update("INSERT INTO manga(title,release_year,status) VALUES ('Наруто',2000,'Выходит'),(' наруто ',2000,'Выходит')");
			var next=org.flywaydb.core.Flyway.configure().dataSource(url,dbUser,dbPassword).schemas(schema).defaultSchema(schema).load();
			assertThrows(org.flywaydb.core.api.FlywayException.class,()->next.migrate());
			assertEquals(2L,isolated.queryForObject("SELECT count(*) FROM manga",Long.class));
			// Только в тестовой схеме разрешаем созданный нами конфликт и проверяем успешную миграцию
			isolated.update("UPDATE manga SET title='Другое название' WHERE title=' наруто '");
			next.migrate();
			assertEquals(2L,isolated.queryForObject("SELECT count(*) FROM manga",Long.class));
			assertThrows(org.springframework.dao.DuplicateKeyException.class,()->isolated.update("INSERT INTO manga(title,release_year,status) VALUES (' наруто ',2000,'Выходит')"));
		} finally {
			// Схему с уникальным именем создал только этот тест
			jdbc.execute("DROP SCHEMA IF EXISTS "+schema+" CASCADE");
			source.destroy();
		}
	}

	// Сбросы принадлежат текущим страницам; внутри коллекции параметры разделов передаются ссылками
	@Test
	void defaultsAndResetLinksRemainLocal() throws Exception {
		mvc.perform(get("/catalog")).andExpect(model().attribute("sort","title")).andExpect(content().string(containsString("href=\"/catalog\"")));
		mvc.perform(get("/collection").with(user(reader))).andExpect(model().attribute("sort","title")).andExpect(model().attribute("section","ALL"));
		mvc.perform(get("/recommendations").with(user(reader))).andExpect(model().attribute("sort","weight"));
		mvc.perform(get("/admin/manga")).andExpect(model().attribute("sort","added_desc"));
		mvc.perform(get("/admin/genres")).andExpect(model().attribute("sort","added_desc"));
		mvc.perform(get("/admin/authors")).andExpect(model().attribute("sort","added_desc"));
		mvc.perform(get("/collection").with(user(reader)).param("section","READING").param("q","abc").param("sort","year"))
				.andExpect(content().string(containsString("/collection?section=READING")))
				.andExpect(content().string(containsString("q=abc")))
				.andExpect(content().string(containsString("sort=year")));
	}
}
