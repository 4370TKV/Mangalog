package mangalog.controller;

import mangalog.repository.UserRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

// Переход в каталог и отдельная страница проверки подключения к БД
@Controller
public class HomeController {

	private final UserRepository userRepository;

	// Получаем репозиторий пользователей через конструктор, который вызывает Spring
	public HomeController(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	// При открытии сайта используем существующий адрес каталога
	@GetMapping("/")
	public String home() {
		return "redirect:/catalog";
	}

	// Диагностику можно открыть отдельно по адресу /db-check
	@GetMapping("/db-check")
	public String index(Model model) {
		// Это проверочная страница, поэтому обращаемся к репозиторию напрямую, без сервиса
		// Исключение из правила слоёв, остальные контроллеры ходят через service
		long userCount = userRepository.count();

		// Передаём количество пользователей в модель под именем userCount
		model.addAttribute("userCount", userCount);

		// Открываем шаблон templates/index.html с результатом проверки БД
		return "index";
	}

}
