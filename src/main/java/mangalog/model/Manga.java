package mangalog.model;

import java.math.BigDecimal;
import java.util.List;

// Данные произведения с авторами и жанрами для чтения каталога
// Для манги без оценок ratingCount равен 0, а averageRating равен null, чтобы страница могла скрыть рейтинг
public record Manga(long id, String title, String description, int releaseYear, String status,
		List<Author> authors, List<Genre> genres, BigDecimal averageRating, long ratingCount) {
}
