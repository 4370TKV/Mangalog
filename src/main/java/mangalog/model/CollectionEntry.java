package mangalog.model;

// Личные сведения о произведении, которое уже находится в коллекции
public record CollectionEntry(long mangaId, ReadingStatus status, boolean favorite) {
}
