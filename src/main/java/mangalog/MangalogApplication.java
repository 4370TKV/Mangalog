package mangalog;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// Точка входа в приложение Spring Boot
// Через @SpringBootApplication включаем поиск компонентов в пакете mangalog и вложенных пакетах
@SpringBootApplication
public class MangalogApplication {

	public static void main(String[] args) {
		// Запускаем контекст Spring и встроенный Tomcat для обработки запросов на порту 8080
		SpringApplication.run(MangalogApplication.class, args);
	}

}
