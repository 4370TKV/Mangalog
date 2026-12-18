package mangalog.controller;

import mangalog.service.RecommendationService;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;

// Страница рекомендаций текущего читателя
@Controller
public class ReaderPageController {
	private final RecommendationService service;

	public ReaderPageController(RecommendationService service) {
		this.service = service;
	}

	// Гостю показываем приглашение на самой странице рекомендаций
	@GetMapping("/recommendations")
	public String recommendations(@RequestParam(defaultValue = "") String q,
			@RequestParam(required = false) Long genreId, @RequestParam(required = false) Long authorId,
			@RequestParam(defaultValue = "") String status,
			@RequestParam(defaultValue = "weight") String sort, Principal principal, Model model) {
		if (principal == null) {
			return "recommendations";
		}
		RecommendationService.Result result = service.find(principal.getName(), q, genreId, authorId, status, sort);
		model.addAttribute("recommendations", result.recommendations());
		model.addAttribute("recommendationMessage", result.message());
		model.addAttribute("authors", service.authors());
		model.addAttribute("genres", service.genres());
		model.addAttribute("statuses", service.releaseStatuses());
		model.addAttribute("q", q);
		model.addAttribute("genreId", genreId);
		model.addAttribute("authorId", authorId);
		model.addAttribute("status", status);
		model.addAttribute("sort", sort);
		return "recommendations";
	}

	@ExceptionHandler(IllegalArgumentException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	@ResponseBody
	public void invalidParameter() {
	}
}
