package mangalog.controller;

import jakarta.servlet.http.HttpSession;
import mangalog.service.RegistrationResult;
import mangalog.service.UserService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.net.URI;

// Страница входа и обработка регистрации
@Controller
public class AuthController {

	private final UserService userService;

	public AuthController(UserService userService) {
		this.userService = userService;
	}

	// Передаём данные для формы входа и регистрации в шаблон login.html
	@GetMapping("/login")
	public String loginPage(@RequestParam(required = false) String returnTo, HttpSession session, Model model) {
		// Получаем в returnTo адрес страницы, с которой открыли форму входа
		// Сохраняем адрес в сессии, чтобы он оставался доступен после ошибки входа или регистрации
		if (returnTo != null) {
			session.setAttribute("loginReturnTo", checkedReturnTo(returnTo));
		}
		// Берём сохранённый адрес из сессии, а при его отсутствии используем каталог
		String saved = (String) session.getAttribute("loginReturnTo");
		model.addAttribute("returnTo", saved == null ? "/catalog" : saved);
		return "login";
	}

	// Возвращаемся по кнопке закрытия формы и удаляем сохранённый адрес из сессии
	@GetMapping("/login/back")
	public String backFromLogin(HttpSession session) {
		String saved = (String) session.getAttribute("loginReturnTo");
		session.removeAttribute("loginReturnTo");
		return "redirect:" + (saved == null ? "/catalog" : saved);
	}

	// Проверяем адрес, чтобы параметр ссылки не мог отправить читателя на чужой сайт
	private String checkedReturnTo(String returnTo) {
		try {
			// Разбираем адрес на путь, параметры и имя сайта, чтобы проверить каждую часть
			URI uri = URI.create(returnTo);
			String path = uri.getRawPath();
			// Разрешаем только известные страницы приложения, чтобы избежать перехода на чужой сайт или обратно на вход
			if (uri.isAbsolute() || uri.getRawAuthority() != null || uri.getRawFragment() != null
					|| path == null || !path.matches("/|/catalog|/catalog/[1-9][0-9]*|/collection|/recommendations")) {
				return "/catalog";
			}
			// Запрещаем управляющие символы и обратную косую черту, в том числе в параметрах поиска
			String decoded = uri.getPath();
			if (uri.getQuery() != null) {
				decoded += uri.getQuery();
			}
			// Проверяем символы пути и параметров после чтения адреса через URI
			if (decoded.chars().anyMatch(c -> c < 32 || c == 127 || c == '\\')) {
				return "/catalog";
			}
			// Кодируем русские буквы и другие символы для передачи адреса в HTTP-заголовке
			return uri.toASCIIString();
		} catch (IllegalArgumentException exception) {
			// Если строка не является корректным адресом, используем каталог
			return "/catalog";
		}
	}

	// Получаем логин и пароль из полей формы с именами username и password
	@PostMapping("/register")
	public String register(@RequestParam(name = "username", defaultValue = "") String username,
						   @RequestParam(name = "password", defaultValue = "") String password,
						   RedirectAttributes redirectAttributes) {
		RegistrationResult result = userService.register(username, password);

		if (result == RegistrationResult.OK) {
			return "redirect:/login?registered";
		}

		String message = switch (result) {
			case TAKEN -> "Логин уже занят";
			case INVALID_USERNAME -> "Логин: 3–32 символа, латинские буквы, цифры и «_»";
			case PASSWORD_TOO_SHORT -> "Пароль должен содержать от 8 до 18 символов";
			case PASSWORD_TOO_LONG -> "Пароль должен содержать от 8 до 18 символов";
			case OK -> throw new IllegalStateException("Успешная регистрация не требует сообщения об ошибке");
		};

		// Spring передаст сообщение и логин следующему открытию формы
		redirectAttributes.addFlashAttribute("registrationError", message);
		redirectAttributes.addFlashAttribute("username", username);
		return "redirect:/login";
	}

	// Направляем в каталог при открытии прежнего адреса успешного входа
	@GetMapping("/success")
	public String successPage() {
		return "redirect:/catalog";
	}

}
