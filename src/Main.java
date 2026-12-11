import java.io.IOException; // Handles errors when reading or saving files.
import java.nio.file.Path; // Builds the data directory path.
import java.util.Arrays; // Splits and displays menu field choices.
import java.util.List; // Stores teams, incidents and input lists.
import java.util.Scanner; // Reads text entered in the console.
import java.util.Set; // Stores unique skills, categories and equipment.
import java.util.concurrent.ExecutionException; // Reports a worker thread failure.
import java.util.function.Function; // Represents a method that validates and converts input.
import java.util.stream.Collectors; // Collects stream results into sets.

public final class Main { // Starts the app and handles the console interface.
    private final Scanner input; // Reads the user's console input.
    private final IncidentManager manager; // Handles the rescue system operations.

    private Main(Scanner input, IncidentManager manager) { // Creates the console with its input and manager.
        this.input = input; // Saves the scanner for reading prompts.
        this.manager = manager; // Saves the manager for processing commands.
    }

    public static void main(String[] args) { // Starts when the user runs Main.
        Path dataDirectory = args.length == 0 ? Path.of("data", "runtime") : Path.of(args[0]); // Uses the default folder unless one is supplied.
        IncidentManager manager = new IncidentManager(new FileManager(dataDirectory)); // Connects the manager to file storage.
        try { // Attempts to load any saved records.
            manager.loadRecords(); // Reads and validates the saved teams and incidents.
        } catch (IOException error) { // Handles a startup file or data error.
            System.err.println("Could not load the records: " + error.getMessage()); // Shows what went wrong.
            return; // Ends startup before any existing data can be replaced.
        }
        try (Scanner scanner = new Scanner(System.in)) { // Opens the input scanner and closes it automatically.
            new Main(scanner, manager).runMenu(); // Starts the interactive menu.
        }
    }

    public void runMenu() { // Displays the menu and processes each choice.
        System.out.println("Urban Wildlife Rescue Coordination System"); // Prints the application title.
        while (true) { // Shows the menu again after each completed operation.
            printMenu(); // Displays the available operations.
            try { // Handles errors from the selected operation.
                switch (readLine("Choose an option: ").strip()) { // Reads the selected menu number.
                    case "1" -> reportIncident(); // Opens the incident reporting workflow.
                    case "2" -> viewIncident(); // Lets the coordinator view saved incident details.
                    case "3" -> registerTeam(); // Registers a rescue team.
                    case "4" -> searchAndAssign(); // Shows suitable teams and allows assignment.
                    case "5" -> updateStatus(); // Updates an assigned incident.
                    case "6" -> generateReport(); // Displays and saves the rescue report.
                    case "7" -> concurrentSearch(); // Searches pending incidents using worker threads.
                    case "0" -> { // Handles the exit option.
                        return; // Ends the menu.
                    }
                    default -> System.out.println("Enter a menu number between 0 and 7."); // Prompts again after an invalid choice.
                }
            } catch (EndOfInput error) { // Handles the closing of the console input.
                return;
            } catch (IllegalArgumentException error) { // Handles a rejected operation or invalid value.
                System.out.println("Error: " + error.getMessage()); // Explains the problem to the user.
            } catch (IOException error) { // Handles a file save failure.
                System.out.println("Could not save the change: " + error.getMessage()); // Shows the file error.
            } catch (ExecutionException error) { // Handles a failure inside a worker task.
                System.out.println("Concurrent search failed: " + error.getCause().getMessage()); // Prints the worker's underlying error.
            } catch (InterruptedException error) { // Handles interruption of concurrent search.
                Thread.currentThread().interrupt(); // Restores the thread's interrupted status.
                System.out.println("Concurrent search was interrupted."); // Explains why the search stopped.
                return;
            }
        }
    }

    private void printMenu() { // Lists all the available console actions.
        System.out.println();
        System.out.println("1. Report incident");
        System.out.println("2. View incident");
        System.out.println("3. Register rescue team");
        System.out.println("4. Search or assign a rescue team");
        System.out.println("5. Update incident status");
        System.out.println("6. Generate rescue report");
        System.out.println("7. Search all pending incidents concurrently");
        System.out.println("0. Exit");
    }

    private void reportIncident() throws IOException { // Reads, validates and saves one reporter submission.
        AnimalCategory category = readEnum(AnimalCategory.class);
        AnimalCondition condition = readEnum(AnimalCondition.class);
        String description = readLine("Description (optional): ");
        String location = readRequired("Approximate location"); //
        int risk = readNumber("Location risk (0 low to 3 very high)", 0, 3);
        int count = readNumber("Number of animals", 1, Integer.MAX_VALUE); // Requires a positive animal count.
        boolean danger = readYesNo("Immediate danger");
        String email = readValue("Reporter email: ", Validation::reporterEmail);
        String phone = readValue("Reporter phone (10 digits starting with 0): ", Validation::reporterPhone);
        Set<String> skills = Set.copyOf(readList("Required rescue skills", false));
        Set<Equipment> equipment = readEquipment("Required equipment");
        RescueIncident.Details details = new RescueIncident.Details(Animal.of(category), condition, description, location, // Groups the incident facts.
                risk, count, danger, email, phone, skills, equipment);
        RescueIncident incident = manager.reportIncident(details); // Creates an ID, calculates priority and saves the record.
        System.out.printf("Incident saved. ID: %s | Priority: %s | Status: %s%n",
                incident.getIncidentId(), incident.getPriority(), incident.getStatus()); // Shows the saved ID, priority and status.
    }

    private void viewIncident() { // Displays a selected incident and its saved information.
        String incidentId = chooseIncident(manager.listIncidents()); // Shows the incident list and obtains a selection.
        if (incidentId == null) { // Checks whether the user returned without selecting.
            return; // Leaves the view screen.
        }
        RescueIncident incident = manager.viewIncident(incidentId);
        RescueIncident.Details details = incident.getDetails();
        System.out.printf("ID: %s%nAnimal: %s | Condition: %s | Count: %d%n",
                incident.getIncidentId(), details.animal().getCategory(), details.condition(), details.animalCount());
        System.out.printf("Location: %s | Risk: %d | Immediate danger: %s%n",
                details.location(), details.locationRisk(), details.immediateDanger() ? "Yes" : "No");
        System.out.println("Description: " + details.description());
        System.out.println("Email: " + (details.reporterEmail().isEmpty() ? "-" : details.reporterEmail()));
        System.out.println("Phone: " + (details.reporterPhone().isEmpty() ? "-" : details.reporterPhone()));
        System.out.println("Skills: " + details.requiredSkills());
        System.out.println("Equipment: " + details.requiredEquipment().stream().map(Equipment::name).sorted().toList());
        System.out.printf("Priority: %s (%d) | Status: %s | Team: %s%n",
                incident.getPriority(), incident.getPriorityScore(), incident.getStatus(),
                incident.getAssignedTeamId().isEmpty() ? "-" : incident.getAssignedTeamId());
    }

    private void registerTeam() throws IOException { // Reads and saves a new team's details.
        String teamId = readRequired("Team ID"); // Asks for an ID such as T01.
        List<String> members = readList("Member names", true); // Requires at least one member.
        Set<AnimalCategory> categories = readValue("Animal categories (BIRD, REPTILE, MAMMAL; comma separated): ", // Asks what the team can handle.
                text -> Arrays.stream(text.split(",", -1)) // Splits the answer into category names.
                        .map(value -> Validation.enumValue(AnimalCategory.class, value)) // Validates each name.
                        .collect(Collectors.toSet())); // Keeps the unique categories.
        Set<String> skills = Set.copyOf(readList("Rescue skills", false)); // Reads the team's skills.
        Set<Equipment> equipment = readEquipment("Available equipment"); // Reads the team's equipment.
        String location = readRequired("Base location"); // Requires the team's base area.
        boolean unavailable = !readYesNo("Is this team available for work"); // Converts the answer into the stored unavailable flag.
        int capacity = readNumber("Maximum simultaneous incidents", 1, Integer.MAX_VALUE); // Requires a positive capacity.
        manager.registerTeam(new RescueTeam(teamId, members, categories, skills, equipment, location, unavailable, capacity)); // Creates and saves the team.
        System.out.println("Rescue team registered: " + teamId); // Confirms registration after saving succeeds.
    }

    private void searchAndAssign() throws IOException { // Finds suitable teams and saves the selected assignment.
        List<RescueIncident> pending = manager.listIncidents().stream() // Reads the ordered incident list.
                .filter(incident -> incident.getStatus() == IncidentStatus.PENDING_ASSIGNMENT).toList(); // Shows incidents that still need a team.
        String incidentId = chooseIncident(pending); // Lets the coordinator choose the incident.
        if (incidentId == null) { // Checks whether the coordinator selected an incident.
            return; // Leaves the assignment screen if there was no selection.
        }
        List<RescueTeam> matches = manager.searchAvailableTeams(incidentId); // Finds and ranks eligible teams.
        if (matches.isEmpty()) { // Checks the no-match case.
            System.out.println("No suitable teams found. The incident remains Pending Assignment."); // Explains why no assignment was made.
            return; // Leaves the incident as pending.
        }
        for (RescueTeam team : matches) { // Shows every eligible team.
            int active = manager.activeCount(team.getTeamId()); // Reads the number of active incidents for the team.
            System.out.printf("%s | %s | %s | active %d/%d%n", // Displays team ID, location, status and workload.
                    team.getTeamId(), team.getBaseLocation(), team.statusFor(active), active, team.getMaxSimultaneousIncidents()); // Supplies the team data.
        }
        while (true) { // Lets the coordinator retry after an invalid team choice.
            String teamId = readLine("Team ID to assign, or Enter to return: ").strip(); // Reads the team to assign.
            if (teamId.isEmpty()) { // Checks whether the coordinator wants to return.
                return; // Leaves the incident unassigned.
            }
            try { // Attempts the selected assignment.
                manager.assignTeam(incidentId, teamId); // Rechecks the team and saves the assignment.
                System.out.println("Assignment saved."); // Confirms the successful write.
                return; // Leaves the assignment screen after success.
            } catch (IllegalArgumentException error) { // Handles an unknown or unsuitable team.
                System.out.println("Error: " + error.getMessage()); // Shows the reason and allows another choice.
            }
        }
    }

    private void updateStatus() throws IOException { // Lets the assigned team update an incident.
        String teamId = readRequired("Your team ID"); // Reads the team ID for the operation.
        String incidentId = chooseIncident(manager.listAssignedIncidents(teamId)); // Shows that team's active incidents.
        if (incidentId == null) { // Checks whether an incident was selected.
            return; // Leaves the update screen if the user cancelled.
        }
        RescueIncident incident = manager.viewIncident(incidentId); // Loads the current record.
        System.out.println("Current status: " + incident.getStatus()); // Shows the existing status.
        System.out.println("Allowed updates: " + incident.allowedStatusChanges()); // Shows the possible next status.
        IncidentStatus status = readValue("New status: ", text -> { // Asks for a new status and retries invalid input.
            IncidentStatus candidate = Validation.enumValue(IncidentStatus.class, text); // Converts text to a status.
            if (!incident.allowedStatusChanges().contains(candidate)) { // Checks that the new status is allowed here.
                throw new IllegalArgumentException("Choose one of the displayed statuses."); // Explains the accepted options.
            }
            return candidate; // Returns the accepted status.
        });
        manager.updateIncidentStatus(incidentId, teamId, status); // Checks the team and saves the change.
        System.out.println("Status update saved."); // Confirms the successful update.
    }

    private void generateReport() throws IOException { // Displays and saves the rescue summary.
        if (manager.listIncidents().isEmpty()) { // Checks whether there is data to report.
            System.out.println("No data found."); // Explains why no report was generated.
            return; // Returns to the menu.
        }
        String report = manager.generateRescueReport(); // Builds the report text from current incidents.
        System.out.println(report); // Displays the report on the console.
        System.out.println("Report saved to " + manager.saveRescueReport(report)); // Saves the report and shows its path.
    }

    private void concurrentSearch() throws InterruptedException, ExecutionException { // Displays results from parallel team searches.
        List<IncidentManager.SearchResult> results = manager.searchPendingConcurrently(); // Starts searches for pending incidents.
        if (results.isEmpty()) { // Checks whether there were any pending incidents.
            System.out.println("No pending incidents to search."); // Explains why there are no results.
            return; // Returns to the menu.
        }
        for (IncidentManager.SearchResult result : results) { // Shows the result for each incident.
            List<String> teamIds = result.teams().stream().map(RescueTeam::getTeamId).toList(); // Extracts the matched team IDs.
            System.out.printf("%s [%s]: %s%n", result.incidentId(), result.workerName(), // Shows the incident and worker name.
                    teamIds.isEmpty() ? "no suitable teams" : teamIds); // Shows either the teams or the no-match message.
        }
    }

    private String chooseIncident(List<RescueIncident> incidents) { // Displays incidents and reads a valid selection.
        if (incidents.isEmpty()) { // Checks whether there is anything to select.
            System.out.println("No incidents found."); // Explains the empty list.
            return null; // Signals that no incident was selected.
        }
        for (RescueIncident incident : incidents) { // Displays one line for each incident.
            System.out.printf("%s | %s | %s | %s%n", incident.getIncidentId(), incident.getDetails().location(), // Shows ID and location.
                    incident.getPriority(), incident.getStatus()); // Adds priority and current status.
        }
        return readValue("Incident ID (or Enter to return): ", value -> { // Reads a selection or allows cancellation.
            String id = value.strip(); // Removes extra spaces around the ID.
            if (id.isEmpty()) { // Checks whether the user pressed Enter.
                return null; // Signals that the user wants to return.
            }
            if (incidents.stream().noneMatch(incident -> incident.getIncidentId().equals(id))) { // Checks the ID against the displayed list.
                throw new IllegalArgumentException("Enter an ID from the displayed list."); // Asks for another selection.
            }
            return id; // Returns the selected incident ID.
        });
    }

    private String readRequired(String label) { // Reads a value that the user must supply.
        return readValue(label + ": ", text -> Validation.required(text, label)); // Retries until the field contains text.
    }

    private int readNumber(String label, int minimum, int maximum) { // Reads a whole number within a range.
        return readValue(label + ": ", text -> { // Asks for the number and prepares to validate it.
            try { // Attempts to convert the answer to an integer.
                return Validation.numberInRange(Integer.parseInt(text.strip()), minimum, maximum, label); // Checks the parsed number against the range.
            } catch (NumberFormatException error) { // Catches letters, decimals and numbers too large for int.
                throw new IllegalArgumentException("Enter a whole number for " + label + "."); // Prompts the user to correct the value.
            }
        });
    }

    private boolean readYesNo(String label) { // Reads a yes-or-no answer.
        return readValue(label + " (yes/no): ", text -> { // Asks the question and checks the response.
            if (text.strip().equalsIgnoreCase("yes")) { // Accepts yes in any letter case.
                return true; // Converts yes to true.
            }
            if (text.strip().equalsIgnoreCase("no")) { // Accepts no in any letter case.
                return false; // Converts no to false.
            }
            throw new IllegalArgumentException("Enter yes or no."); // Asks again for any other value.
        });
    }

    private <E extends Enum<E>> E readEnum(Class<E> type) { // Reads a value from a known enum.
        String prompt = type.getSimpleName() + " " + Arrays.toString(type.getEnumConstants()) + ": "; // Displays the supported choices.
        return readValue(prompt, text -> Validation.enumValue(type, text)); // Converts a valid choice and retries invalid responses.
    }

    private List<String> readList(String label, boolean required) { // Reads comma-separated items.
        String prompt = label + " (comma separated" + (required ? "" : ", optional") + "): "; // Labels optional input clearly.
        return readValue(prompt, text -> { // Applies the same prompt until its input is valid.
            if (text.isBlank() && !required) { // Checks for a blank answer to an optional question.
                return List.of(); // Returns an empty list.
            }
            return Arrays.stream(text.split(",", -1)).map(item -> Validation.listItem(item, label)).toList(); // Splits and validates the items.
        });
    }

    private Set<Equipment> readEquipment(String label) { // Reads equipment names as a set of equipment objects.
        return readList(label, false).stream().map(Equipment::new).collect(Collectors.toSet()); // Converts names and combines duplicates.
    }

    private <T> T readValue(String prompt, Function<String, T> parse) { // Handles input retries for any validated field.
        while (true) { // Continues until a valid answer is given.
            String answer = readLine(prompt); // Shows the prompt and reads the answer.
            try { // Tries to parse and validate the answer.
                return parse.apply(answer); // Returns the validated value.
            } catch (IllegalArgumentException error) { // Handles an invalid answer.
                System.out.println("Error: " + error.getMessage()); // Shows the reason before repeating the prompt.
            }
        }
    }

    private String readLine(String prompt) { // Reads a single line from the console.
        System.out.print(prompt); // Shows the question beside the cursor.
        if (!input.hasNextLine()) { // Checks whether the console input has closed.
            throw new EndOfInput(); // Lets the menu exit cleanly.
        }
        return input.nextLine(); // Returns the line entered by the user.
    }

    private static final class EndOfInput extends RuntimeException { // Signals the end of console input.
        private static final long serialVersionUID = 1L; // Identifies the version of this exception class.
    }
}