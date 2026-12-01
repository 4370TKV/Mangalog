package mangalog;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Проверяем создание контекста приложения с подключением к PostgreSQL
// Для запуска теста нужны работающая база и настройки подключения через переменные окружения
@SpringBootTest
class MangalogApplicationTests {

	@Test
	void contextLoads() {
		// Spring загружает контекст перед вызовом метода, а ошибка загрузки приводит к провалу теста
	}

}
