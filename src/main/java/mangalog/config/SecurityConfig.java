package mangalog.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.http.HttpMethod;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

// Правила доступа к страницам, входа и выхода из аккаунта
@Configuration
@org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
public class SecurityConfig {

	// Правила доступа к страницам и форма входа
	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http.authorizeHttpRequests(auth -> auth
				// Проверяем роль до остальных правил, включая прямые POST-запросы
				.requestMatchers("/admin", "/admin/**").hasRole("ADMIN")
				// Разрешаем гостю открывать главную, форму входа, диагностику и страницу ошибок
				// Через /error Spring Boot показывает ошибку, поэтому этот адрес тоже доступен гостю
				.requestMatchers("/", "/login", "/login/back", "/register", "/error", "/db-check").permitAll()
				// Гость может читать каталог, карточки манги и справочники для фильтров
				.requestMatchers(HttpMethod.GET, "/api/manga", "/api/manga/{id}", "/api/authors", "/api/genres").permitAll()
				// Гость может открыть каталог и страницу манги
				.requestMatchers(HttpMethod.GET, "/catalog", "/catalog/{id}").permitAll()
				// Разрешаем гостю загружать стили, скрипты и изображения страниц
				.requestMatchers(HttpMethod.GET, "/css/**", "/js/**", "/images/**", "/webjars/**", "/favicon.ico").permitAll()
				// На страницах коллекции и рекомендаций гость видит приглашение войти
				.requestMatchers(HttpMethod.GET, "/collection", "/recommendations").permitAll()
				// Для остальных адресов требуем вход в аккаунт
				.anyRequest().authenticated()
		);

		// Spring Security обрабатывает POST /login с полями username и password
		// Пользователя получаем через DbUserDetailsService, а пароль проверяем с помощью BCrypt
		http.formLogin(form -> form
				// Указываем адрес формы, которую возвращает AuthController
				.loginPage("/login")
				// Значение true задаёт переход в каталог даже после открытия защищённого адреса
				.defaultSuccessUrl("/catalog", true)
				// При неверном логине или пароле Spring Security направляет на /login?error
				// Разрешаем открывать форму и сообщение об ошибке без входа
				.permitAll()
		);

		// После завершения сессии открываем каталог, где читатель уже будет гостем
		http.logout(logout -> logout.logoutSuccessUrl("/catalog"));
		// Учитываем активные сессии, чтобы старый логин не оставался в других входах после смены
		http.sessionManagement(session -> session.maximumSessions(-1).sessionRegistry(sessionRegistry()));

		return http.build();
	}

	// Создаём общий PasswordEncoder с BCrypt для регистрации и проверки пароля при входе
	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	public org.springframework.security.core.session.SessionRegistry sessionRegistry() {
		return new org.springframework.security.core.session.SessionRegistryImpl();
	}

}
