package mangalog.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

// Передаём адрес текущей страницы для ссылки входа без JavaScript
@ControllerAdvice
public class HeaderModelAdvice {
	@ModelAttribute
	public void currentPage(HttpServletRequest request, Model model) {
		String path = request.getRequestURI().substring(request.getContextPath().length());
		String query = request.getQueryString();
		model.addAttribute("currentPage", path + (query == null ? "" : "?" + query));
	}
}
