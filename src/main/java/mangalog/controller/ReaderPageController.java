package mangalog.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

// Пока страницы содержат только сообщения; персональные данные не загружаются.
@Controller
public class ReaderPageController {

	@GetMapping("/collection")
	public String collection() {
		return "collection";
	}

	@GetMapping("/recommendations")
	public String recommendations() {
		return "recommendations";
	}
}
