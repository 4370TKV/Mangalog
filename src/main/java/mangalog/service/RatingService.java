package mangalog.service;

import mangalog.model.Rating;
import mangalog.repository.RatingRepository;
import org.springframework.stereotype.Service;

@Service
public class RatingService {
	private final RatingRepository repository;

	public RatingService(RatingRepository repository) {
		this.repository = repository;
	}

	// Проверяем шкалу до обращения к базе, а ограничение таблицы дополнительно защищает данные
	public boolean save(String username, long mangaId, int score) {
		check(username, mangaId);
		if (score < 1 || score > 10) {
			throw new IllegalArgumentException("Оценка должна быть от 1 до 10");
		}
		return repository.save(username, mangaId, score);
	}

	// Получаем оценку для формы на странице произведения
	public Rating find(String username, long mangaId) {
		check(username, mangaId);
		return repository.find(username, mangaId);
	}

	// Повторное удаление своей оценки безопасно, чужие записи не затрагиваем
	public void remove(String username, long mangaId) {
		check(username, mangaId);
		repository.remove(username, mangaId);
	}

	// Не принимаем пустого владельца и неверный номер произведения
	private void check(String username, long mangaId) {
		if (username == null || username.isBlank() || mangaId <= 0) {
			throw new IllegalArgumentException("Неверный пользователь или номер манги");
		}
	}
}
