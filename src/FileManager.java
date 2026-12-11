import java.io.BufferedReader; // reads text one line at a time.
import java.io.BufferedWriter; // writes text efficiently.
import java.io.IOException; // represents a file read or write failure.
import java.nio.charset.StandardCharsets; // gives access to UTF-8 text encoding.
import java.nio.file.AtomicMoveNotSupportedException; // handles file systems without an atomic move.
import java.nio.file.Files; // provides file operations.
import java.nio.file.Path; // represents a file or directory path.
import java.nio.file.StandardCopyOption; // provides file replacement options.
import java.util.ArrayList; // builds collections of CSV rows.
import java.util.Arrays; // converts a split array to a list.
import java.util.Collection; // accepts different collections of teams or incidents.
import java.util.List; // keeps fields in CSV column order.
import java.util.Set; // stores unique skills and equipment.
import java.util.function.Function; // represents a method that converts one CSV row.
import java.util.stream.Collectors; // collects stream results into a set or string.

public final class FileManager { // handles CSV storage and report files.
    private static final List<String> INCIDENT_HEADER = List.of( // defines the new incident CSV columns in order.
            "incident_id", "animal_type", "condition", "description", "location", // identifies and describes the incident.
            "location_risk", "animal_count", "immediate_danger", "reporter_email", "reporter_phone", // stores risk and separate contact fields.
            "required_skills", "required_equipment", "priority_score", "priority", "status", "assigned_team_id"); // stores matching and assignment data.
    private static final List<String> LEGACY_INCIDENT_HEADER = List.of( // defines the old incident format.
            "incident_id", "animal_type", "condition", "description", "location", // preserves the original ordering.
            "location_risk", "animal_count", "immediate_danger", "reporter_contact", // uses the former single contact field.
            "required_skills", "required_equipment", "priority_score", "priority", "status", "assigned_team_id"); // lists the remaining old columns.
    private static final List<String> TEAM_HEADER = List.of( // defines the team CSV columns.
            "team_id", "members", "animal_categories", "skills", "equipment", // stores the identity and abilities.
            "base_location", "unavailable", "max_simultaneous_incidents"); // stores location, availability and capacity.

    private final Path directory; // keeps the folder where the app stores its files.

    public FileManager(Path directory) { // Creates a file manager for the selected directory.
        this.directory = directory.toAbsolutePath().normalize(); // stores a full and consistent directory path.
    }

    public List<RescueIncident> loadIncidents() throws IOException { // loads incidents from either supported CSV format.
        return read(directory.resolve("incidents.csv"), List.of(INCIDENT_HEADER, LEGACY_INCIDENT_HEADER), // accepts both headers.
                this::decodeIncident); // converts every valid row into an incident object.
    }

    private RescueIncident decodeIncident(List<String> row) { // rebuilds one incident from a CSV row.
        boolean legacy = row.size() == LEGACY_INCIDENT_HEADER.size(); // detects the old single-contact format.
        String contact = row.get(8); // reads either the legacy contact or the new email field.
        String email = legacy && !contact.contains("@") ? "" : contact; // leaves email blank when a legacy row holds only a phone.
        String phone = legacy ? (contact.contains("@") ? "" : contact) : row.get(9); // reads the appropriate phone value.
        int skillsColumn = legacy ? 9 : 10; // accounts for the extra column in the new format.
        RescueIncident.Details details = new RescueIncident.Details( // rebuilds the submitted details.
                Animal.of(Validation.enumValue(AnimalCategory.class, row.get(1))), // recreates the correct animal subclass.
                Validation.enumValue(AnimalCondition.class, row.get(2)), // restores the animal condition.
                row.get(3), row.get(4), Integer.parseInt(row.get(5)), // restores description, location and risk.
                Integer.parseInt(row.get(6)), bool(row.get(7)), email, phone, // restores count, danger and contacts.
                Set.copyOf(split(row.get(skillsColumn))), equipment(row.get(skillsColumn + 1))); // restores skills and equipment.
        return new RescueIncident(row.get(0), details, Integer.parseInt(row.get(skillsColumn + 2)), // restores the ID and numeric score.
                Validation.enumValue(PriorityLevel.class, row.get(skillsColumn + 3)), // restores the priority category.
                Validation.enumValue(IncidentStatus.class, row.get(skillsColumn + 4)), // restores the status.
                row.get(skillsColumn + 5)); // restores the assigned team ID.
    }

    public List<RescueTeam> loadTeams() throws IOException { // loads the registered rescue teams.
        return read(directory.resolve("teams.csv"), List.of(TEAM_HEADER), row -> { // opens the team file and converts each row.
            Set<AnimalCategory> categories = split(row.get(2)).stream() // reads the list of supported categories.
                    .map(value -> Validation.enumValue(AnimalCategory.class, value)) // converts category text to enum values.
                    .collect(Collectors.toSet()); // stores unique categories.
            return new RescueTeam(row.get(0), split(row.get(1)), categories, // rebuilds the identity, members and categories.
                    Set.copyOf(split(row.get(3))), equipment(row.get(4)), row.get(5), // restores skills, equipment and base location.
                    bool(row.get(6)), Integer.parseInt(row.get(7))); // restores availability and capacity.
        });
    }

    public void saveIncidents(Collection<RescueIncident> incidents) throws IOException { // saves all incidents in the new format.
        List<List<String>> rows = new ArrayList<>(); // prepares the list of incident rows.
        for (RescueIncident incident : incidents) { // visits each incident to save.
            RescueIncident.Details details = incident.getDetails(); // reads the incident's submitted information.
            rows.add(List.of(incident.getIncidentId(), details.animal().getCategory().name(), details.condition().name(), // stores the identity and animal information.
                    details.description(), details.location(), Integer.toString(details.locationRisk()), // stores location and risk.
                    Integer.toString(details.animalCount()), Boolean.toString(details.immediateDanger()), // converts count and danger to text.
                    details.reporterEmail(), details.reporterPhone(), // saves contact details in separate columns.
                    join(details.requiredSkills()), equipmentNames(details.requiredEquipment()), // converts lists to CSV field text.
                    Integer.toString(incident.getPriorityScore()), incident.getPriority().name(), // stores the score and category.
                    incident.getStatus().name(), incident.getAssignedTeamId())); // stores the status and team link.
        }
        writeCsv("incidents.csv", INCIDENT_HEADER, rows); // writes the header and incident rows.
    }

    public void saveTeams(Collection<RescueTeam> teams) throws IOException { // saves all registered rescue teams.
        List<List<String>> rows = new ArrayList<>(); // prepares the list of team rows.
        for (RescueTeam team : teams) { // visits each team to save.
            rows.add(List.of(team.getTeamId(), String.join("|", team.getMembers()), // stores the ID and member names.
                    join(team.getSupportedCategories().stream().map(Enum::name).toList()), // stores the category names.
                    join(team.getSkills()), equipmentNames(team.getEquipment()), team.getBaseLocation(), // stores abilities and location.
                    Boolean.toString(team.isUnavailable()), Integer.toString(team.getMaxSimultaneousIncidents()))); // stores availability and capacity.
        }
        writeCsv("teams.csv", TEAM_HEADER, rows); // writes the header and team rows.
    }

    public Path saveReport(String report) throws IOException { // writes the assembled report text.
        return writeSafely("rescue-report.txt", writer -> writer.write(report)); // Returns the location of the saved report.
    }

    private static <T> List<T> read(Path path, List<List<String>> acceptedHeaders, // accepts a path and its supported headers.
                                    Function<List<String>, T> convert) throws IOException { // accepts a method to convert each row.
        List<T> result = new ArrayList<>(); // prepares the list of loaded objects.
        if (Files.notExists(path)) { // checks for a first run without a data file.
            return result; // returns an empty dataset.
        }
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) { // opens the file and closes it automatically.
            List<String> header = parse(reader.readLine()); // reads the first line as the column names.
            if (!acceptedHeaders.contains(header)) { // checks that the columns match a supported version.
                throw new IOException(path.getFileName() + " has an invalid CSV header."); // stops before using the wrong columns.
            }
            int lineNumber = 1; // counts the header as the first line.
            String line; // holds the current CSV line.
            while ((line = reader.readLine()) != null) { // reads one row at a time until the end.
                lineNumber++; // tracks the row number for error messages.
                try { // validates the current row.
                    List<String> fields = parse(line); // splits the row into fields.
                    if (fields.size() != header.size()) { // compares the row length with the header.
                        throw new IllegalArgumentException("Unexpected number of fields."); // rejects a malformed row.
                    }
                    result.add(convert.apply(fields)); // builds and stores the object represented by this row.
                } catch (IllegalArgumentException error) { // catches invalid values or invalid CSV quoting.
                    throw new IOException(path.getFileName() + ", line " + lineNumber + ": " + error.getMessage(), error); // Shows the file and row.
                }
            }
        } catch (IllegalArgumentException error) { // catches invalid quoting in the header.
            throw new IOException(path.getFileName() + ", line 1: " + error.getMessage(), error); // reports a header parsing error.
        }
        return result; // returns the validated objects.
    }

    private static List<String> parse(String line) { // reads CSV fields while respecting quotes and commas.
        if (line == null) { // checks for an empty file.
            return List.of(); // returns no fields for the missing line.
        }
        List<String> values = new ArrayList<>(); // holds all fields in this row.
        StringBuilder value = new StringBuilder(); // builds the current field character by character.
        boolean quoted = false; // tracks whether the current field is inside quotation marks.
        boolean closed = false; // tracks whether a quoted field has just ended.
        for (int i = 0; i < line.length(); i++) { // reads every character on the line.
            char character = line.charAt(i); // gets the character at the current position.
            if (quoted) { // handles characters inside a quoted field.
                if (character != '"') { // checks for an ordinary character.
                    value.append(character); // preserves the character, including any comma.
                } else if (i + 1 < line.length() && line.charAt(i + 1) == '"') { // detects an escaped quote.
                    value.append('"'); // stores one literal quote.
                    i++; // skips the second quote in the escaped pair.
                } else { // handles the closing quote.
                    quoted = false; // leaves the quoted field.
                    closed = true; // allows a separator or the end of the line next.
                }
            } else if (character == ',') { // detects a separator outside quotes.
                values.add(value.toString()); // saves the current field.
                value.setLength(0); // clears the buffer for the next field.
                closed = false; // resets the closed-field flag.
            } else if (character == '"' && value.length() == 0 && !closed) { // detects the start of a quoted field.
                quoted = true; // treats later commas as text until the field closes.
            } else if (closed || character == '"') { // detects a bad character after a closing quote or a stray quote.
                throw new IllegalArgumentException("Invalid quoting."); // rejects the malformed field.
            } else { // handles an ordinary unquoted character.
                value.append(character); // adds the character to the field.
            }
        }
        if (quoted) { // checks for a missing closing quote.
            throw new IllegalArgumentException("Unclosed quoted field."); // reports the malformed row.
        } // ends the closing quote check.
        values.add(value.toString()); // adds the last field, even if it is blank.
        return values; // returns all fields in column order.
    }

    private void writeCsv(String name, List<String> header, List<List<String>> rows) throws IOException { // writes one CSV file.
        writeSafely(name, writer -> { // uses a temporary file while building the new version.
            writeRow(writer, header); // writes the column names first.
            for (List<String> row : rows) { // visits every prepared row.
                writeRow(writer, row); // writes the row as properly quoted CSV.
            }
        });
    }

    private Path writeSafely(String name, WriterAction action) throws IOException { // replaces a file after writing its new contents.
        Files.createDirectories(directory); // creates the data folder if it is missing.
        Path destination = directory.resolve(name); // builds the final file path.
        Path temp = Files.createTempFile(directory, "rescue-", ".tmp"); // creates a temporary file in the same folder.
        try { // ensures the temporary file is cleaned up.
            try (BufferedWriter writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) { // opens the temporary file.
                action.write(writer); // writes the CSV rows or report text.
            } // closes and flushes the writer.
            try { // first tries to replace the file in a single move.
                Files.move(temp, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); // replaces the saved version.
            } catch (AtomicMoveNotSupportedException error) { // handles file systems that lack this option.
                Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING); // uses a supported replacement move instead.
            } // ends the replacement attempt.
            return destination; // gives the caller the final file location.
        } finally { // runs whether saving succeeds or fails.
            Files.deleteIfExists(temp); // removes a leftover temporary file.
        }
    }

    private static void writeRow(BufferedWriter writer, List<String> fields) throws IOException { // writes one quoted CSV row.
        String row = fields.stream() // processes each field independently.
                .map(value -> "\"" + value.replace("\"", "\"\"") + "\"") // escapes internal quotes and surrounds the field with quotes.
                .collect(Collectors.joining(",")); // joins the fields with CSV separators.
        writer.write(row); // writes the complete row.
        writer.newLine(); // moves to the next line.
    }

    private static boolean bool(String value) { // converts stored Boolean text.
        return switch (value) { // accepts only the values written by this application.
            case "true" -> true; // restores a true value.
            case "false" -> false; // restores a false value.
            default -> throw new IllegalArgumentException("Expected true or false, got " + value); //rejects invalid data.
        };
    }

    private static List<String> split(String value) { // reads a list stored in one CSV field.
        return value.isEmpty() ? List.of() : Arrays.asList(value.split("\\|", -1)); // splits on the vertical bar.
    }

    private static Set<Equipment> equipment(String value) { // recreates equipment objects from saved names.
        return split(value).stream().map(Equipment::new).collect(Collectors.toSet()); // builds a set of equipment objects.
    }

    private static String join(Collection<String> values) { // prepares a collection for storage inside one CSV field.
        return values.stream().sorted().collect(Collectors.joining("|")); // sorts the values and joins them with vertical bars.
    }

    private static String equipmentNames(Set<Equipment> values) { // converts an equipment set to CSV field text.
        return join(values.stream().map(Equipment::name).toList()); // extracts the equipment names and joins them.
    }

    @FunctionalInterface // Identifies an interface with one required method.
    private interface WriterAction { // Describes an operation using a file writer.
        void write(BufferedWriter writer) throws IOException; // Lets the caller define what to write.
    }
}