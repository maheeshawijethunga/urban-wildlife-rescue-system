import java.util.Locale;

public record Equipment(String name) {
    public Equipment {
        name = Validation.listItem(name, "Equipment name").toLowerCase(Locale.ROOT);
    }
}