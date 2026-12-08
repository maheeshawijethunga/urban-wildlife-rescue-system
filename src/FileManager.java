import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class FileManager {
    private static final List<String> INCIDENT_HEADER = List.of(
            "incident_id", "animal_type", "condition", "description", "location",
            "location_risk", "animal_count", "immediate_danger", "reporter_contact",
            "required_skills", "required_equipment", "priority_score", "priority",
            "status", "assigned_team_id"
    );

    private static final List<String> TEAM_HEADER = List.of(
            "team_id", "members", "animal_categories", "skills", "equipment",
            "base_location", "unavailable", "max_simultaneous_incidents"
    );

    private final Path directory;

    public FileManager(Path directory) {
        this.directory = directory.toAbsolutePath().normalize();
    }

    public List<RescueIncident> loadIncidents() throws IOException {
        return read(directory.resolve("incidents.csv"), INCIDENT_HEADER, row -> {
            RescueIncident.Details details = new RescueIncident.Details(
                    Animal.of(Validation.enumValue(AnimalCategory.class, row.get(1))),
                    Validation.enumValue(AnimalCondition.class, row.get(2)),
                    row.get(3),
                    row.get(4),
                    Integer.parseInt(row.get(5)),
                    Integer.parseInt(row.get(6)),
                    bool(row.get(7)),
                    row.get(8),
                    Set.copyOf(split(row.get(9))),
                    equipment(row.get(10))
            );

            return new RescueIncident(
                    row.get(0),
                    details,
                    Integer.parseInt(row.get(11)),
                    Validation.enumValue(PriorityLevel.class, row.get(12)),
                    Validation.enumValue(IncidentStatus.class, row.get(13)),
                    row.get(14)
            );
        });
    }

    public List<RescueTeam> loadTeams() throws IOException {
        return read(directory.resolve("teams.csv"), TEAM_HEADER, row -> new RescueTeam(
                row.get(0),
                split(row.get(1)),
                split(row.get(2)).stream()
                        .map(value -> Validation.enumValue(AnimalCategory.class, value))
                        .collect(Collectors.toSet()),
                Set.copyOf(split(row.get(3))),
                equipment(row.get(4)),
                row.get(5),
                bool(row.get(6)),
                Integer.parseInt(row.get(7))
        ));
    }

    public void saveIncidents(Collection<RescueIncident> incidents) throws IOException {
        List<List<String>> rows = new ArrayList<>();
        for (RescueIncident incident : incidents) {
            RescueIncident.Details details = incident.getDetails();
            rows.add(List.of(
                    incident.getIncidentId(),
                    details.animal().getCategory().name(),
                    details.condition().name(),
                    details.description(),
                    details.location(),
                    Integer.toString(details.locationRisk()),
                    Integer.toString(details.animalCount()),
                    Boolean.toString(details.immediateDanger()),
                    details.reporterContact(),
                    join(details.requiredSkills()),
                    equipmentNames(details.requiredEquipment()),
                    Integer.toString(incident.getPriorityScore()),
                    incident.getPriority().name(),
                    incident.getStatus().name(),
                    incident.getAssignedTeamId()
            ));
        }
        writeCsv("incidents.csv", INCIDENT_HEADER, rows);
    }

    public void saveTeams(Collection<RescueTeam> teams) throws IOException {
        List<List<String>> rows = new ArrayList<>();
        for (RescueTeam team : teams) {
            rows.add(List.of(
                    team.getTeamId(),
                    String.join("|", team.getMembers()),
                    join(team.getSupportedCategories().stream().map(Enum::name).toList()),
                    join(team.getSkills()),
                    equipmentNames(team.getEquipment()),
                    team.getBaseLocation(),
                    Boolean.toString(team.isUnavailable()),
                    Integer.toString(team.getMaxSimultaneousIncidents())
            ));
        }
        writeCsv("teams.csv", TEAM_HEADER, rows);
    }

    public Path saveReport(String report) throws IOException {
        return writeAtomically("rescue-report.txt", writer -> writer.write(report));
    }

    private static <T> List<T> read(Path path, List<String> header,
                                    Function<List<String>, T> convert) throws IOException {
        List<T> result = new ArrayList<>();
        if (Files.notExists(path)) {
            return result;
        }

        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            int lineNumber = 1;
            if (!header.equals(parse(reader.readLine()))) {
                throw new IOException(path.getFileName() + " has an invalid CSV header.");
            }

            String line;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                try {
                    List<String> fields = parse(line);
                    if (fields.size() != header.size()) {
                        throw new IllegalArgumentException("Unexpected number of fields.");
                    }
                    result.add(convert.apply(fields));
                } catch (IllegalArgumentException error) {
                    throw new IOException(path.getFileName() + ", line " + lineNumber
                            + ": " + error.getMessage(), error);
                }
            }
        } catch (IllegalArgumentException error) {
            throw new IOException(
                    path.getFileName() + ", line 1: " + error.getMessage(), error);
        }
        return result;
    }

    private static List<String> parse(String line) {
        if (line == null) {
            return List.of();
        }

        List<String> values = new ArrayList<>();
        StringBuilder value = new StringBuilder();
        boolean quoted = false;
        boolean closed = false;

        for (int i = 0; i < line.length(); i++) {
            char character = line.charAt(i);

            if (quoted) {
                if (character != '"') {
                    value.append(character);
                } else if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    value.append('"');
                    i++;
                } else {
                    quoted = false;
                    closed = true;
                }
            } else if (character == ',') {
                values.add(value.toString());
                value.setLength(0);
                closed = false;
            } else if (character == '"' && value.length() == 0 && !closed) {
                quoted = true;
            } else if (closed || character == '"') {
                throw new IllegalArgumentException("Invalid quoting.");
            } else {
                value.append(character);
            }
        }

        if (quoted) {
            throw new IllegalArgumentException("Unclosed quoted field.");
        }

        values.add(value.toString());
        return values;
    }

    private void writeCsv(String name, List<String> header, List<List<String>> rows)
            throws IOException {
        writeAtomically(name, writer -> {
            writeRow(writer, header);
            for (List<String> row : rows) {
                writeRow(writer, row);
            }
        });
    }

    private Path writeAtomically(String name, WriterAction action) throws IOException {
        Files.createDirectories(directory);
        Path destination = directory.resolve(name);
        Path temp = Files.createTempFile(directory, "rescue-", ".tmp");

        try {
            try (BufferedWriter writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                action.write(writer);
            }

            try {
                Files.move(temp, destination,
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING);
            }
            return destination;
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void writeRow(BufferedWriter writer, List<String> fields) throws IOException {
        writer.write(fields.stream()
                .map(value -> "\"" + value.replace("\"", "\"\"") + "\"")
                .collect(Collectors.joining(",")));
        writer.newLine();
    }

    private static boolean bool(String value) {
        return switch (value) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new IllegalArgumentException(
                    "Expected true or false, got " + value);
        };
    }

    private static List<String> split(String value) {
        return value.isEmpty() ? List.of() : Arrays.asList(value.split("\\|", -1));
    }

    private static Set<Equipment> equipment(String value) {
        return split(value).stream().map(Equipment::new).collect(Collectors.toSet());
    }

    private static String join(Collection<String> values) {
        return values.stream().sorted().collect(Collectors.joining("|"));
    }

    private static String equipmentNames(Set<Equipment> values) {
        return join(values.stream().map(Equipment::name).toList());
    }

    @FunctionalInterface
    private interface WriterAction {
        void write(BufferedWriter writer) throws IOException;
    }
}