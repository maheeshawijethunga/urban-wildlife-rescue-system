import java.util.Collection;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

final class Validation {
    private Validation() {}

    static String required(String value, String label) {
        String text = optional(value, label);
        if (text.isEmpty()) {
            throw new IllegalArgumentException(label + " is required.");
        }
        return text;
    }

    static String optional(String value, String label) {
        if (value == null) {
            return "";
        }
        if (value.contains("\r") || value.contains("\n")) {
            throw new IllegalArgumentException(label + " must be on one line.");
        }
        return value.strip();
    }

    static String listItem(String value, String label) {
        String text = required(value, label);
        if (text.contains("|")) {
            throw new IllegalArgumentException(label + " cannot contain |.");
        }
        return text;
    }

    static String reporterContact(String value) {
        String contact = required(value, "Reporter contact");
        if (contact.matches("[^@\\s]+@[^@\\s.]+(?:\\.[^@\\s.]+)+")) {
            return contact;
        }
        if (contact.matches("\\+?[0-9 ()-]+")) {
            int digits = contact.replaceAll("[^0-9]", "").length();
            if (digits >= 7 && digits <= 15) {
                return contact;
            }
        }
        throw new IllegalArgumentException(
                "Enter a valid contact email or a phone number with 7 to 15 digits.");
    }

    static Set<String> canonicalSet(Collection<String> values, String label) {
        return values.stream()
                .map(value -> listItem(value, label).toLowerCase(Locale.ROOT))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    static int numberInRange(int value, int min, int max, String label) {
        if (value < min || value > max) {
            throw new IllegalArgumentException(
                    label + " must be between " + min + " and " + max + ".");
        }
        return value;
    }

    static <E extends Enum<E>> E enumValue(Class<E> type, String text) {
        try {
            return Enum.valueOf(
                    type, text.strip().toUpperCase(Locale.ROOT).replace(' ', '_'));
        } catch (IllegalArgumentException ignored) {
            throw new IllegalArgumentException(
                    "Invalid " + type.getSimpleName() + ": " + text);
        }
    }

    static <T> T nonNull(T value, String label) {
        return Objects.requireNonNull(value, label + " is required.");
    }
}