package mangalog.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import mangalog.service.AccountResult;
import mangalog.service.AccountService;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AccountController {
	private final AccountService service;
	private final org.springframework.security.core.session.SessionRegistry sessions;

	public AccountController(AccountService service, org.springframework.security.core.session.SessionRegistry sessions) {
		this.service = service;
		this.sessions = sessions;
	}

	@GetMapping("/account")
	public String page(Authentication authentication, Model model) {
		model.addAttribute("currentUsername", authentication.getName());
		return "account";
	}

	// Общая форма меняет заполненные поля вместе и остаётся на странице настроек
	@PostMapping("/account/update")
	public String update(@RequestParam(defaultValue = "") String newUsername,
			@RequestParam(defaultValue = "") String currentPassword,
			@RequestParam(defaultValue = "") String newPassword,
			Authentication authentication, HttpServletRequest request, HttpServletResponse response,
			RedirectAttributes redirect) {
		AccountResult result = service.changeCredentials(authentication.getName(), newUsername, currentPassword, newPassword);
		if (result == AccountResult.OK && !newUsername.equals(authentication.getName())) {
			updateSession(newUsername, authentication, request, response);
		}
		redirect.addFlashAttribute(result == AccountResult.OK ? "accountMessage" : "accountError", result.getMessage());
		return "redirect:/account";
	}

	// После сохранения логина обновляем текущую сессию, чтобы личные данные оставались доступны
	@PostMapping("/account/username")
	public String username(@RequestParam(defaultValue = "") String newUsername, Authentication authentication,
			HttpServletRequest request, HttpServletResponse response, RedirectAttributes redirect) {
		AccountResult result = service.changeUsername(authentication.getName(), newUsername);
		if (result == AccountResult.OK) {
			updateSession(newUsername, authentication, request, response);
		}
		return report(result, redirect);
	}

	// После смены логина обновляем текущий вход и завершаем другие сессии со старым именем
	private void updateSession(String newUsername, Authentication authentication,
			HttpServletRequest request, HttpServletResponse response) {
		String sessionId = request.getSession().getId();
		for (Object principal : sessions.getAllPrincipals()) {
			String name = principal instanceof org.springframework.security.core.userdetails.UserDetails details
					? details.getUsername() : principal.toString();
			if (name.equals(authentication.getName())) {
				for (var session : sessions.getAllSessions(principal, false)) {
					if (!session.getSessionId().equals(sessionId)) {
						session.expireNow();
					}
				}
			}
		}
		sessions.removeSessionInformation(sessionId);
		sessions.registerNewSession(sessionId, newUsername);
		var updated = UsernamePasswordAuthenticationToken.authenticated(newUsername, null, authentication.getAuthorities());
		var context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(updated);
		SecurityContextHolder.setContext(context);
		new HttpSessionSecurityContextRepository().saveContext(context, request, response);
	}

	// Пароли не передаём ни в модель, ни в сообщение после перенаправления
	@PostMapping("/account/password")
	public String password(@RequestParam(defaultValue = "") String currentPassword,
			@RequestParam(defaultValue = "") String newPassword, Authentication authentication, RedirectAttributes redirect) {
		return report(service.changePassword(authentication.getName(), currentPassword, newPassword), redirect);
	}

	// Интерфейс получает только результат и безопасное сообщение
	private String report(AccountResult result, RedirectAttributes redirect) {
		redirect.addFlashAttribute(result == AccountResult.OK ? "accountMessage" : "accountError", result.getMessage());
		return "redirect:/catalog";
	}
}
