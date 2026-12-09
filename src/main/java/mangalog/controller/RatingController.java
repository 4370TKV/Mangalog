package mangalog.controller;

import mangalog.service.RatingService;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class RatingController {
	private final RatingService service;

	public RatingController(RatingService service) {
		this.service = service;
	}

	// Одной формой устанавливаем или меняем оценку, владельца берём из текущей сессии
	@PostMapping("/ratings/{mangaId}")
	public String save(@PathVariable long mangaId, @RequestParam int score, Principal principal) {
		if (!service.save(principal.getName(), mangaId, score)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Манга не найдена");
		}
		return "redirect:/catalog/" + mangaId;
	}

	// После удаления снова открываем карточку с пересчитанным рейтингом
	@PostMapping("/ratings/{mangaId}/remove")
	public String remove(@PathVariable long mangaId, Principal principal) {
		service.remove(principal.getName(), mangaId);
		return "redirect:/catalog/" + mangaId;
	}

	// Неверная шкала или номер произведения дают ответ 400
	@ExceptionHandler(IllegalArgumentException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	@ResponseBody
	public void invalidParameter() {
	}

	// Мангу вне коллекции нельзя оценить даже при прямой отправке запроса
	@ExceptionHandler(IllegalStateException.class)
	@ResponseStatus(HttpStatus.CONFLICT)
	@ResponseBody
	public void mangaOutsideCollection() {
	}
}
