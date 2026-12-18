package mangalog.model;

import java.util.List;

// Произведение, сумма весов и жанры, по которым оно подошло читателю
public record Recommendation(Manga manga, long weight, List<Genre> matchedGenres) {
}
