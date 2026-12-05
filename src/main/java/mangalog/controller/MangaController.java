package mangalog.controller;

import mangalog.model.*;
import mangalog.service.MangaService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

// Контроллер возвращает данные каталога в JSON
@RestController
@RequestMapping("/api")
public class MangaController {
	private final MangaService service;

	public MangaController(MangaService service) {
		this.service = service;
	}

	// Возвращаем найденные произведения в JSON, используя те же параметры, что и HTML-каталог
	@GetMapping("/manga")
	public List<Manga> catalog(@RequestParam(defaultValue = "") String q,
			@RequestParam(required = false) Long genreId, @RequestParam(required = false) Long authorId,
			@RequestParam(defaultValue = "title") String sort) {
		return service.find(q, genreId, authorId, sort);
	}

	// Получаем одно произведение по id из адреса запроса
	@GetMapping("/manga/{id}")
	public ResponseEntity<Manga> details(@PathVariable long id) {
		// Если сервис нашёл мангу, клиент получит карточку. Если такого id нет, клиент получит 404
		return ResponseEntity.of(service.findById(id));
	}

	// Возвращаем список авторов для выбора в фильтре каталога
	@GetMapping("/authors")
	public List<Author> authors() {
		return service.authors();
	}

	// Возвращаем список жанров для выбора в фильтре каталога
	@GetMapping("/genres")
	public List<Genre> genres() {
		return service.genres();
	}

	// Преобразуем ошибку проверки параметров в HTTP-ответ 400
	@ExceptionHandler(IllegalArgumentException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	public void invalidParameter() {
	}
}
