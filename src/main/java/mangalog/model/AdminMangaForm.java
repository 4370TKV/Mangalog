package mangalog.model;

import java.util.List;

// Только редактируемые данные формы, без рейтинга и личных сведений читателя
public record AdminMangaForm(String title, String description, Integer releaseYear, String status,
		List<Long> authorIds, List<Long> genreIds) {
}
