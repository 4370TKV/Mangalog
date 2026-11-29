package mangalog.controller;

import mangalog.service.RegistrationResult;
import mangalog.service.UserService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

// страницы входа, регистрации и успешного входа
@Controller
public class AuthController {

	private final UserService userService;

	public AuthController(UserService userService) {
		this.userService = userService;
	}

	// показывает форму входа и регистрации по шаблону login.html
	@GetMapping("/login")
	public String loginPage() {
		return "login";
	}

	// принимает форму регистрации. username и password - это name полей в форме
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
			case PASSWORD_TOO_SHORT -> "Пароль: не короче 8 символов";
			case PASSWORD_TOO_LONG -> "Пароль: не больше 72 байт в UTF-8";
			case OK -> throw new IllegalStateException("Успешная регистрация не требует сообщения об ошибке");
		};

		// Spring передаст сообщение и логин следующему открытию формы
		redirectAttributes.addFlashAttribute("registrationError", message);
		redirectAttributes.addFlashAttribute("username", username);
		return "redirect:/login";
	}

	// страница после успешного входа по шаблону success.html
	@GetMapping("/success")
	public String successPage() {
		return "success";
	}

}
