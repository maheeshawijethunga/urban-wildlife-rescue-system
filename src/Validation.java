import java.util.Collection;  // accepts different collections of values to validate
import java.util.Locale;  // makes the upper class and lower class conversions consistent
import java.util.Objects;   //provides a check for missing objects
import java.util.Set;   //store unique values
import java.util.TreeSet; // stores unique values in sorted order
import java.util.stream.Collectors;

final class Validation { // holds checks shared by the console and data classes
    private Validation() {} // prevents creation of this utility class

    static String required(String value, String label) {   // checks a compulsory text field
        String text = optional(value, label); // cleans the value before checking it
        if (text.isEmpty()) {   // detects a blank reply
            throw new IllegalArgumentException(label + " is required.");   // explain which field is missing
        }
        return text;   // gives the caller the cleaned text
    }

    static String optional(String value, String label) {  // cleans a text field that may be empty
        if (value == null) {  // checks whether any text was supplied
            return "";  // represents missing optional texts as empty string
        }
        if (value.contains("\r") || value.contains("\n")) {  // checks for a line break
            throw new IllegalArgumentException(label + " must be on one line.");  // Explain the expected input
        }
        return value.strip();   // removes the spaces from the beginning and end
    }

    static String listItem(String value, String label) {  // checks one value from a list
        String text = required(value, label); // Requires the list item to contain text
        if (text.contains("|")) { // checks for the separator used in saved lists
            throw new IllegalArgumentException(label + " cannot contain |."); //Protects the saved list format
        }
        return text; // returns a valid list item
    }

    static String reporterEmail(String value) { // checks an email entered for a new report
        return storedEmail(required(value, "Reporter email")); // requires a value and checks its email format
    }

    static String reporterPhone(String value) { // Checks a phone number entered for a new report.
        String phone = required(value, "Reporter phone"); // Keeps the number as text to preserve its leading zero.
        if (!phone.matches("0[0-9]{9}")) { // Requires a zero followed by nine digits.
            throw new IllegalArgumentException("Enter 10 digits starting with 0, without spaces or dashes."); // Explains the chosen format.
        }
        return phone; // Returns the valid phone number.
    }

    static String storedEmail(String value) { // Reads an email from new or older records.
        String email = optional(value, "Reporter email"); // Older records can have only a phone.
        if (!email.isEmpty() && !email.matches("[^@\\s]+@[^@\\s.]+(?:\\.[^@\\s.]+)+")) { // Checks the structure of a supplied email.
            throw new IllegalArgumentException("Enter a valid email address."); // Gives a clear validation message.
        }
        return email; // Returns the email or an empty string.
    }

    static String storedPhone(String value) { // Reads a phone saved under the old or new rules.
        String phone = optional(value, "Reporter phone"); // Older records can have only an email.
        if (phone.isEmpty()) { // Checks for a missing phone in an older record.
            return phone; // Keeps that missing phone as an empty string.
        }
        int digits = phone.replaceAll("[^0-9]", "").length(); // Counts digits without spaces or punctuation.
        if (!phone.matches("\\+?[0-9 ()-]+") || digits < 7 || digits > 15) { // Applies the old range to saved numbers.
            throw new IllegalArgumentException("Invalid saved reporter phone."); // Reports a malformed stored phone.
        }
        return phone; // Preserves the phone in its saved format.
    }

    static Set<String> canonicalSet(Collection<String> values, String label) {  // cleans a set of skills or requirements
        Set<String> result = new TreeSet<>(); // Creates a sorted set that remove duplicates
        for (String value : values) { // visites each supplied team
            result.add(listItem(value, label).toLowerCase(Locale.ROOT)); // Validates the item and ignores letter case
        }
        return result; // returns the cleaned set
    }

    static int numberInRange(int value, int min, int max, String label) { // checks an inclusive number range
        if (value < min || value > max) { // detects the number outside the limits
            throw new IllegalArgumentException(   // shows the allowed range
                    label + " must be between " + min + " and " + max + ".");
        }
        return value; // returns the valid number
    }

    static <E extends Enum<E>> E enumValue(Class<E> type, String text) { // Converts typed text to an enum value.
        String name = text.strip().toUpperCase(Locale.ROOT).replace(' ', '_'); // Converts phrases like Pending Assignment to enum format.
        try { // Attempts the conversion.
            return Enum.valueOf(type, name); // Returns the matching enum constant.
        } catch (IllegalArgumentException error) { // Handles an option absent from the enum.
            throw new IllegalArgumentException("Invalid " + type.getSimpleName() + ": " + text); // Names the invalid input.
        }
    }

    static <T> T nonNull(T value, String label) { // Checks that a required object exists.
        return Objects.requireNonNull(value, label + " is required."); // Returns the object or throws an error.
    }
}