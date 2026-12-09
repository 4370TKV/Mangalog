package mangalog.model;

// Личная оценка произведения, владелец определяется по текущему входу
public record Rating(long mangaId, int score) {
}
