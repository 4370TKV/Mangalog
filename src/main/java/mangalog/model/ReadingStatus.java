package mangalog.model;

// Личный статус чтения существует отдельно от статуса выхода произведения
public enum ReadingStatus {
	PLANNED("В планах"),
	READING("Читаю"),
	COMPLETED("Прочитано"),
	DROPPED("Брошено");

	private final String label;

	ReadingStatus(String label) {
		this.label = label;
	}

	// В форме показываем подпись, а в запросах и базе используем имя enum
	public String getLabel() {
		return label;
	}
}
