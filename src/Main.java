import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class Main {
    private final Scanner input;
    private final IncidentManager manager;

    private Main(Scanner input, IncidentManager manager) {
        this.input = input;
        this.manager = manager;
    }

    public static void main(String[] args) {
        Path dataDirectory = args.length == 0
                ? Path.of("data", "runtime")
                : Path.of(args[0]);
        IncidentManager manager = new IncidentManager(new FileManager(dataDirectory));

        try {
            manager.loadRecords();
        } catch (IOException error) {
            System.err.println("Could not load the records: " + error.getMessage());
            return;
        }

        try (Scanner scanner = new Scanner(System.in)) {
            new Main(scanner, manager).runMenu();
        }
    }

    public void runMenu() {
        System.out.println("Urban Wildlife Rescue Coordination System");

        while (true) {
            System.out.println("""

                    1. Report incident
                    2. View incident
                    3. Register rescue team
                    4. Search or assign a rescue team
                    5. Update incident status
                    6. Generate rescue report
                    7. Search all pending incidents concurrently
                    0. Exit
                    """);

            try {
                switch (readLine("Choose an option: ").strip()) {
                    case "1" -> reportIncident();
                    case "2" -> viewIncident();
                    case "3" -> registerTeam();
                    case "4" -> searchAndAssign();
                    case "5" -> updateStatus();
                    case "6" -> generateReport();
                    case "7" -> concurrentSearch();
                    case "0" -> {
                        return;
                    }
                    default -> System.out.println("Enter a menu number between 0 and 7.");
                }
            } catch (EndOfInput done) {
                return;
            } catch (IllegalArgumentException error) {
                System.out.println("Error: " + error.getMessage());
            } catch (IOException error) {
                System.out.println("Could not save the change: " + error.getMessage());
            } catch (ExecutionException error) {
                System.out.println("Concurrent search failed: " + error.getCause().getMessage());
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                System.out.println("Concurrent search was interrupted.");
                return;
            }
        }
    }

    private void reportIncident() throws IOException {
        AnimalCategory category = readEnum(AnimalCategory.class);
        AnimalCondition condition = readEnum(AnimalCondition.class);
        String description = readLine("Description (optional): ");
        String location = readRequired("Approximate location");
        int risk = readNumber("Location risk (0 low to 3 very high)", 0, 3);
        int count = readNumber("Number of animals", 1, Integer.MAX_VALUE);
        boolean danger = readYesNo("Immediate danger");
        String contact = readValue("Reporter phone or email: ", Validation::reporterContact);
        Set<String> skills = Set.copyOf(readList("Required rescue skills", false));
        Set<Equipment> equipment = readEquipment("Required equipment");

        RescueIncident.Details details = new RescueIncident.Details(
                Animal.of(category), condition, description, location,
                risk, count, danger, contact, skills, equipment);

        RescueIncident incident = manager.reportIncident(details);
        System.out.printf("Incident saved. ID: %s | Priority: %s | Status: %s%n",
                incident.getIncidentId(), incident.getPriority(), incident.getStatus());
    }

    private void viewIncident() {
        String incidentId = chooseIncident(manager.listIncidents());
        if (incidentId == null) {
            return;
        }

        RescueIncident incident = manager.viewIncident(incidentId);
        RescueIncident.Details details = incident.getDetails();

        System.out.printf(
                "ID: %s%nAnimal: %s | Condition: %s | Count: %d%n"
                        + "Location: %s | Risk: %d | Immediate danger: %s%n"
                        + "Description: %s%nContact: %s%nSkills: %s | Equipment: %s%n"
                        + "Priority: %s (%d) | Status: %s | Team: %s%n",
                incident.getIncidentId(),
                details.animal().getCategory(),
                details.condition(),
                details.animalCount(),
                details.location(),
                details.locationRisk(),
                details.immediateDanger() ? "Yes" : "No",
                details.description(),
                details.reporterContact(),
                details.requiredSkills(),
                details.requiredEquipment().stream().map(Equipment::name).sorted().toList(),
                incident.getPriority(),
                incident.getPriorityScore(),
                incident.getStatus(),
                incident.getAssignedTeamId().isEmpty() ? "-" : incident.getAssignedTeamId()
        );
    }

    private void registerTeam() throws IOException {
        String teamId = readRequired("Team ID");
        List<String> members = readList("Member names", true);

        Set<AnimalCategory> categories = readValue(
                "Animal categories (BIRD, REPTILE, MAMMAL; comma separated): ",
                text -> Arrays.stream(text.split(",", -1))
                        .map(value -> Validation.enumValue(AnimalCategory.class, value))
                        .collect(Collectors.toSet())
        );

        Set<String> skills = Set.copyOf(readList("Rescue skills", false));
        Set<Equipment> equipment = readEquipment("Available equipment");
        String location = readRequired("Base location");
        boolean unavailable = !readYesNo("Is this team available for work");
        int capacity = readNumber("Maximum simultaneous incidents", 1, Integer.MAX_VALUE);

        manager.registerTeam(new RescueTeam(
                teamId, members, categories, skills, equipment, location, unavailable, capacity));
        System.out.println("Rescue team registered: " + teamId);
    }

    private void searchAndAssign() throws IOException {
        List<RescueIncident> pending = manager.listIncidents().stream()
                .filter(incident -> incident.getStatus() == IncidentStatus.PENDING_ASSIGNMENT)
                .toList();

        String incidentId = chooseIncident(pending);
        if (incidentId == null) {
            return;
        }

        List<RescueTeam> matches = manager.searchAvailableTeams(incidentId);
        if (matches.isEmpty()) {
            System.out.println("No suitable teams found. The incident remains Pending Assignment.");
            return;
        }

        for (RescueTeam team : matches) {
            int active = manager.activeCount(team.getTeamId());
            System.out.printf("%s | %s | %s | active %d/%d%n",
                    team.getTeamId(), team.getBaseLocation(), team.statusFor(active),
                    active, team.getMaxSimultaneousIncidents());
        }

        String teamId = readLine("Team ID to assign, or Enter to return: ").strip();
        if (!teamId.isEmpty()) {
            manager.assignTeam(incidentId, teamId);
            System.out.println("Assignment saved.");
        }
    }

    private void updateStatus() throws IOException {
        String teamId = readRequired("Your team ID");
        String incidentId = chooseIncident(manager.listAssignedIncidents(teamId));
        if (incidentId == null) {
            return;
        }

        RescueIncident incident = manager.viewIncident(incidentId);
        System.out.println("Current status: " + incident.getStatus());
        System.out.println("Allowed updates: " + incident.allowedStatusChanges());

        IncidentStatus status = readValue("New status: ", text -> {
            IncidentStatus candidate = Validation.enumValue(IncidentStatus.class, text);
            if (!incident.allowedStatusChanges().contains(candidate)) {
                throw new IllegalArgumentException("Choose one of the displayed statuses.");
            }
            return candidate;
        });

        manager.updateIncidentStatus(incidentId, teamId, status);
        System.out.println("Status update saved.");
    }

    private void generateReport() throws IOException {
        if (manager.listIncidents().isEmpty()) {
            System.out.println("No data found.");
            return;
        }

        String report = manager.generateRescueReport();
        System.out.println(report);
        System.out.println("Report saved to " + manager.saveRescueReport(report));
    }

    private void concurrentSearch() throws InterruptedException, ExecutionException {
        List<IncidentManager.SearchResult> results = manager.searchPendingConcurrently();

        if (results.isEmpty()) {
            System.out.println("No pending incidents to search.");
            return;
        }

        for (IncidentManager.SearchResult result : results) {
            List<String> teamIds = result.teams().stream().map(RescueTeam::getTeamId).toList();
            System.out.printf("%s [%s]: %s%n",
                    result.incidentId(), result.workerName(),
                    teamIds.isEmpty() ? "no suitable teams" : teamIds);
        }
    }

    private String chooseIncident(List<RescueIncident> incidents) {
        if (incidents.isEmpty()) {
            System.out.println("No incidents found.");
            return null;
        }

        for (RescueIncident incident : incidents) {
            System.out.printf("%s | %s | %s | %s%n",
                    incident.getIncidentId(), incident.getDetails().location(),
                    incident.getPriority(), incident.getStatus());
        }

        return readValue("Incident ID (or Enter to return): ", value -> {
            String id = value.strip();
            if (id.isEmpty()) {
                return null;
            }
            if (incidents.stream().noneMatch(incident -> incident.getIncidentId().equals(id))) {
                throw new IllegalArgumentException("Enter an ID from the displayed list.");
            }
            return id;
        });
    }

    private String readRequired(String label) {
        return readValue(label + ": ", text -> Validation.required(text, label));
    }

    private int readNumber(String label, int minimum, int maximum) {
        return readValue(label + ": ", text -> {
            try {
                return Validation.numberInRange(
                        Integer.parseInt(text.strip()), minimum, maximum, label);
            } catch (NumberFormatException ignored) {
                throw new IllegalArgumentException(
                        "Enter a whole number for " + label + ".");
            }
        });
    }

    private boolean readYesNo(String label) {
        return readValue(label + " (yes/no): ", text -> {
            if (text.strip().equalsIgnoreCase("yes")) {
                return true;
            }
            if (text.strip().equalsIgnoreCase("no")) {
                return false;
            }
            throw new IllegalArgumentException("Enter yes or no.");
        });
    }

    private <E extends Enum<E>> E readEnum(Class<E> type) {
        return readValue(
                type.getSimpleName() + " " + Arrays.toString(type.getEnumConstants()) + ": ",
                text -> Validation.enumValue(type, text));
    }

    private List<String> readList(String label, boolean required) {
        return readValue(
                label + " (comma separated" + (required ? "" : ", optional") + "): ",
                text -> {
                    if (text.isBlank() && !required) {
                        return List.of();
                    }
                    return Arrays.stream(text.split(",", -1))
                            .map(item -> Validation.listItem(item, label))
                            .toList();
                });
    }

    private Set<Equipment> readEquipment(String label) {
        return readList(label, false).stream()
                .map(Equipment::new)
                .collect(Collectors.toSet());
    }

    private <T> T readValue(String prompt, Function<String, T> parse) {
        while (true) {
            String answer = readLine(prompt);
            try {
                return parse.apply(answer);
            } catch (IllegalArgumentException error) {
                System.out.println("Error: " + error.getMessage());
            }
        }
    }

    private String readLine(String prompt) {
        System.out.print(prompt);
        if (!input.hasNextLine()) {
            throw new EndOfInput();
        }
        return input.nextLine();
    }

    private static final class EndOfInput extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}