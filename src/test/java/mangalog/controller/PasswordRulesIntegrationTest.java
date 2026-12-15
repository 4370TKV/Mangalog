package mangalog.controller;

import mangalog.service.*;
import mangalog.repository.*;
import mangalog.model.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Границы пароля и сообщения регистрации и настроек на настоящей PostgreSQL
@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser(roles="ADMIN")
@EnabledIfEnvironmentVariable(named="DB_URL", matches="jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/mangalog_test")
class PasswordRulesIntegrationTest {
	@Autowired private JdbcTemplate jdbc;
	@Autowired private MockMvc mvc;
	@Autowired private UserService users;
	@Autowired private UserRepository userRepository;
	@Autowired private AccountService accounts;
	@Autowired private PasswordEncoder encoder;
	private String prefix;
	private String reader;

	// Для проверки паролей создаём отдельного пользователя с настоящим хешем
	@BeforeEach
	void prepare() {
		prefix="test_"+UUID.randomUUID().toString().substring(0,8);
		reader=prefix+"r";
		userRepository.save(reader,encoder.encode("password"));
	}

	// Удаляем только пользователей с уникальным префиксом этого сценария
	@AfterEach
	void cleanup() {
		jdbc.update("DELETE FROM users WHERE starts_with(username,?)",prefix);
	}
	// Обе границы считаем одинаково для латиницы и кириллицы
	@Test
	void passwordBoundariesInAllThreeOperations() {
		for(String symbol:List.of("a","я")) {
			for(int count:new int[]{7,8,18,19}) {
				String name=prefix+UUID.randomUUID().toString().substring(0,6);
				String password=symbol.repeat(count);
				boolean valid=count==8 || count==18;
				assertEquals(valid?RegistrationResult.OK:count<8?RegistrationResult.PASSWORD_TOO_SHORT:RegistrationResult.PASSWORD_TOO_LONG,
						users.register(name,password));
				assertEquals(valid?AccountResult.OK:count<8?AccountResult.PASSWORD_TOO_SHORT:AccountResult.PASSWORD_TOO_LONG,
						accounts.changePassword(reader,"password",password));
				if(valid) assertEquals(AccountResult.OK,accounts.changePassword(reader,password,"password"));
				String adminName=prefix+UUID.randomUUID().toString().substring(0,6);
				var init=new mangalog.config.AdminInitializer(userRepository,encoder,adminName,password);
				if(valid) {
					init.run(null);
					assertEquals("ADMIN",userRepository.findByUsername(adminName).getRole());
					assertTrue(encoder.matches(password,userRepository.findByUsername(adminName).getPasswordHash()));
					// Следующий вариант тоже проверяет создание первого администратора
					jdbc.update("DELETE FROM users WHERE username=?",adminName);
				} else assertThrows(IllegalStateException.class,()->init.run(null));
			}
		}
	}

	// Подсказку не показываем, обе ошибки длины объясняем одинаково
	@Test
	void passwordMessagesWithoutHints() throws Exception {
		mvc.perform(get("/login")).andExpect(content().string(not(containsString("Пароль: от 8 до 18 символов"))));
		mvc.perform(get("/account").with(user(reader))).andExpect(content().string(not(containsString("Пароль: от 8 до 18 символов"))));
		for(String password:List.of("a".repeat(7),"a".repeat(19))) {
			String message="Пароль должен содержать от 8 до 18 символов";
			mvc.perform(post("/register").with(csrf()).param("username",prefix+"new").param("password",password))
					.andExpect(flash().attribute("registrationError",message));
			mvc.perform(post("/account/password").with(user(reader)).with(csrf()).param("currentPassword","password").param("newPassword",password))
					.andExpect(flash().attribute("accountError",message));
		}
		String hash=userRepository.findByUsername(reader).getPasswordHash();
		assertEquals(AccountResult.WRONG_PASSWORD,accounts.changePassword(reader,"wrong","newpassword"));
		assertEquals(hash,userRepository.findByUsername(reader).getPasswordHash());
	}
}
