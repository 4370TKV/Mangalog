package mangalog.controller;

import mangalog.service.RecommendationService;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

// Страница рекомендаций текущего читателя
@Controller
public class ReaderPageController {
	private final RecommendationService service;

	public ReaderPageController(RecommendationService service) {
		this.service = service;
	}

	// Гостя направляем на существующую форму входа с приглашением и адресом возврата
	@GetMapping("/recommendations")
	public String recommendations(Principal principal, Model model, RedirectAttributes redirect) {
		if (principal == null) {
			redirect.addFlashAttribute("loginMessage", "Войдите или зарегистрируйтесь, чтобы получать рекомендации");
			redirect.addAttribute("returnTo", "/recommendations");
			return "redirect:/login";
		}
		RecommendationService.Result result = service.find(principal.getName());
		model.addAttribute("recommendations", result.recommendations());
		model.addAttribute("recommendationMessage", result.message());
		return "recommendations";
	}
}
