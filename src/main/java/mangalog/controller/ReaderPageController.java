package mangalog.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

// Страницы коллекции и рекомендаций с сообщениями для гостя и вошедшего пользователя
@Controller
public class ReaderPageController {

	// Открываем шаблон коллекции, где содержимое зависит от наличия входа
	@GetMapping("/collection")
	public String collection() {
		return "collection";
	}

	// Открываем шаблон рекомендаций с общей шапкой навигации
	@GetMapping("/recommendations")
	public String recommendations() {
		return "recommendations";
	}
}
