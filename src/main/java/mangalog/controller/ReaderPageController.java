package mangalog.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

// Страница рекомендаций с сообщениями для гостя и вошедшего пользователя
@Controller
public class ReaderPageController {

	// Открываем шаблон рекомендаций с общей шапкой навигации
	@GetMapping("/recommendations")
	public String recommendations() {
		return "recommendations";
	}
}
