import java.io.IOException; // Handles errors when loading or saving.
import java.nio.file.Path; // Returns the saved report path.
import java.util.ArrayList; // Builds lists of teams and search results.
import java.util.Comparator; // Sorts incident records by priority.
import java.util.LinkedHashMap; // Stores records by ID in insertion order.
import java.util.List; // Returns collections of records in order.
import java.util.Locale; // Keeps incident ID formatting consistent.
import java.util.Map; // Stores records and workloads by ID.
import java.util.concurrent.ExecutionException; // Reports an error in a worker task.
import java.util.concurrent.ExecutorService; // Manages the worker threads.
import java.util.concurrent.Executors; // Creates the worker thread pool.
import java.util.concurrent.Future; // Represents a search result that will be available later.
import java.util.regex.Pattern; // Identifies IDs that use the new short format.

public final class IncidentManager { // Coordinates the main rescue system workflows.
    public record SearchResult(String incidentId, List<RescueTeam> teams, String workerName) { } // Stores one worker's result.
    private static final Pattern SHORT_ID = Pattern.compile("INC-([0-9]+)"); // Recognizes a short ID and captures its number.
    private final Map<String, RescueIncident> incidents = new LinkedHashMap<>(); // Stores incidents by their IDs.
    private final Map<String, RescueTeam> teams = new LinkedHashMap<>(); // Stores teams by their IDs.
    private final PriorityCalculator calculator = new PriorityCalculator(); // Calculates incident priority.
    private final TeamMatcher matcher = new TeamMatcher(); // Checks and ranks rescue teams.
    private final FileManager files; // Loads and saves the application's data.

    public IncidentManager(FileManager files) { // Creates a manager with a file manager.
        this.files = files; // Saves the component used for file handling.
    }

    public void loadRecords() throws IOException { // Loads and validates the saved records at startup.
        Map<String, RescueTeam> loadedTeams = new LinkedHashMap<>(); // Holds teams while checking the loaded data.
        Map<String, RescueIncident> loadedIncidents = new LinkedHashMap<>(); // Holds incidents while checking the loaded data.
        for (RescueTeam team : files.loadTeams()) { // Visits each saved team.
            if (loadedTeams.putIfAbsent(team.getTeamId(), team) != null) { // Checks whether that ID has already been loaded.
                throw new IOException("Duplicate team ID: " + team.getTeamId()); // Rejects duplicate team records.
            }
        }
        Map<String, Integer> active = new LinkedHashMap<>(); // Counts active assignments for each loaded team.
        for (RescueIncident incident : files.loadIncidents()) { // Visits each saved incident.
            String id = incident.getIncidentId(); // Reads the incident identifier.
            String teamId = incident.getAssignedTeamId(); // Reads the assigned team, if present.
            if (loadedIncidents.putIfAbsent(id, incident) != null) { // Checks for another incident with this ID.
                throw new IOException("Duplicate incident ID: " + id); // Rejects duplicate incident records.
            }
            if (!teamId.isEmpty() && !loadedTeams.containsKey(teamId)) { // Checks the assigned team link.
                throw new IOException("Unknown team " + teamId + " in incident " + id + "."); // Rejects a reference to a missing team.
            }
            if (incident.getStatus() == IncidentStatus.ASSIGNED) { // Counts incidents still being handled.
                int count = active.merge(teamId, 1, Integer::sum); // Adds one active assignment to that team's count.
                if (count > loadedTeams.get(teamId).getMaxSimultaneousIncidents()) { // Compares the count with capacity.
                    throw new IOException("Saved assignments exceed team " + teamId + "'s capacity."); // Rejects an overloaded saved team.
                }
            }
            if (calculator.classify(incident.getPriorityScore()) != incident.getPriority()) { // Checks that the stored priority matches its score.
                throw new IOException("Invalid priority score/category pair in incident " + id + "."); // Rejects inconsistent priority data.
            }
        }
        teams.clear(); // Clears the previous teams after validation succeeds.
        teams.putAll(loadedTeams); // Installs the checked team records.
        incidents.clear(); // Clears the previous incidents after validation succeeds.
        incidents.putAll(loadedIncidents); // Installs the checked incident records.
    }

    public RescueIncident reportIncident(RescueIncident.Details details) throws IOException { // Creates and saves a new report.
        Validation.reporterEmail(details.reporterEmail()); // Requires a valid email for new reports.
        Validation.reporterPhone(details.reporterPhone()); // Requires a valid 10-digit phone for new reports.
        int score = calculator.calculateScore(details); // Calculates the incident's urgency score.
        RescueIncident incident = new RescueIncident(generateIncidentId(), details, score, calculator.classify(score), // Builds the incident with its new ID.
                IncidentStatus.PENDING_ASSIGNMENT, ""); // Starts the incident without an assigned team.
        saveIncidentChange(incident); // Saves the complete record before confirming success.
        return incident; // Gives the console the saved incident.
    }

    public RescueIncident viewIncident(String incidentId) { // Finds a single incident by ID.
        RescueIncident incident = incidents.get(incidentId); // Looks up the requested record.
        if (incident == null) { // Checks whether the ID exists.
            throw new IllegalArgumentException("No incident with ID " + incidentId + "."); // Explains why it could not be found.
        }
        return incident; // Gives the caller the saved incident.
    }

    public List<RescueIncident> listIncidents() { // Returns all incidents in priority order.
        return incidents.values().stream() // Visits every saved incident.
                .sorted(Comparator.comparing(RescueIncident::getPriority) // Puts Critical first and Low last.
                        .thenComparing(Comparator.comparingInt(RescueIncident::getPriorityScore).reversed())) // Puts higher scores first inside one category.
                .toList(); // Returns the sorted incidents.
    }

    public List<RescueIncident> listAssignedIncidents(String teamId) { // Gets the active incidents assigned to one team.
        requireTeam(teamId); // Checks that the team exists.
        return listIncidents().stream() // Reads the ordered incident list.
                .filter(incident -> incident.getStatus() == IncidentStatus.ASSIGNED // Keeps active assignments only.
                        && incident.getAssignedTeamId().equals(teamId)) // Keeps incidents assigned to this team.
                .toList(); // Returns the team's active incidents.
    }

    public void registerTeam(RescueTeam team) throws IOException { // Registers a team and persists it.
        if (teams.containsKey(team.getTeamId())) { // Checks if the ID is already used.
            throw new IllegalArgumentException("That team ID already exists."); // Prevents duplicate teams.
        }
        List<RescueTeam> updated = new ArrayList<>(teams.values()); // Copies the current teams for saving.
        updated.add(team); // Adds the new team to the copy.
        files.saveTeams(updated); // Saves the updated list to CSV.
        teams.put(team.getTeamId(), team); // Updates memory after a successful write.
    }

    public List<RescueTeam> searchAvailableTeams(String incidentId) { // Finds eligible teams for a pending incident.
        RescueIncident incident = viewIncident(incidentId); // Looks up the selected incident.
        if (incident.getStatus() != IncidentStatus.PENDING_ASSIGNMENT) { // Checks whether the incident needs a team.
            throw new IllegalArgumentException("Select a pending incident."); // Rejects a search for an already assigned or completed incident.
        }
        return matcher.findSuitableTeams(incident, teams.values(), workloads()); // Finds suitable teams using current workloads.
    }

    public void assignTeam(String incidentId, String teamId) throws IOException { // Assigns a selected team to an incident.
        RescueIncident incident = viewIncident(incidentId); // Finds the incident.
        RescueTeam team = requireTeam(teamId); // Finds the chosen team.
        String reason = matcher.rejectionReason(team, incident, activeCount(teamId)); // Rechecks suitability before saving.
        if (reason != null) { // Checks whether any matching rule failed.
            throw new IllegalArgumentException(reason); // Shows why the team cannot be assigned.
        }
        saveIncidentChange(incident.assignTo(teamId)); // Saves the incident with its new assignment.
    }

    public void updateIncidentStatus(String incidentId, String teamId, IncidentStatus status) throws IOException { // Saves a status change.
        RescueIncident incident = viewIncident(incidentId); // Finds the incident being updated.
        requireTeam(teamId); // Checks the supplied team ID.
        if (!teamId.equals(incident.getAssignedTeamId())) { // Checks that this is the assigned team.
            throw new IllegalArgumentException("Only the assigned team can update this incident."); // Prevents another team from changing it.
        }
        saveIncidentChange(incident.updateStatus(status)); // Validates and saves the new status.
    }

    public int activeCount(String teamId) { // Gets the current number of active incidents for a team.
        return workloads().getOrDefault(teamId, 0); // Returns zero when the team has no active incidents.
    }

    public String generateRescueReport() { // Builds the text for the rescue report.
        StringBuilder report = new StringBuilder(); // Collects the report lines.
        List<RescueIncident> ordered = listIncidents(); // Gets the incidents once in priority order.
        for (IncidentStatus status : IncidentStatus.values()) { // Creates one section for each status.
            List<RescueIncident> group = ordered.stream().filter(incident -> incident.getStatus() == status).toList(); // Selects incidents in this section.
            report.append(status).append(" (").append(group.size()).append(")\n"); // Prints the section and its incident count.
            for (RescueIncident incident : group) { // Adds a line for every incident in this section.
                report.append(String.format("%s | %s | %s | %s%n", // Formats a summary without reporter contact details.
                        incident.getIncidentId(), incident.getDetails().animal().getCategory(), // Shows the ID and animal category.
                        incident.getDetails().location(), incident.getPriority())); // Shows the location and priority.
            }
        }
        return report.toString(); // Returns the complete report.
    }

    public Path saveRescueReport(String report) throws IOException { // Writes the prepared report.
        return files.saveReport(report); // Delegates the write and returns its location.
    }

    public List<SearchResult> searchPendingConcurrently() throws InterruptedException, ExecutionException { // Searches pending incidents using worker threads.
        List<RescueIncident> pending = listIncidents().stream() // Reads the incidents in priority order.
                .filter(incident -> incident.getStatus() == IncidentStatus.PENDING_ASSIGNMENT).toList(); // Selects incidents that need a team.
        if (pending.isEmpty()) { // Checks whether there is any search work.
            return List.of(); // Returns an empty result when there are no pending incidents.
        }
        List<RescueTeam> teamSnapshot = List.copyOf(teams.values()); // Gives workers a stable copy of the team list.
        Map<String, Integer> workloadSnapshot = Map.copyOf(workloads()); // Gives workers a stable copy of workloads.
        ExecutorService workers = Executors.newFixedThreadPool(Math.min(2, pending.size())); // Starts up to two workers.
        try { // Ensures the worker pool is shut down after the search.
            List<Future<SearchResult>> results = new ArrayList<>(); // Stores a reference to each submitted task.
            for (RescueIncident incident : pending) { // Submits one search for each pending incident.
                results.add(workers.submit(() -> new SearchResult(incident.getIncidentId(), // Associates the result with this incident.
                        matcher.findSuitableTeams(incident, teamSnapshot, workloadSnapshot), // Searches using the stable team data.
                        Thread.currentThread().getName()))); // Records which worker performed the search.
            }
            List<SearchResult> matches = new ArrayList<>(); // Collects the finished searches.
            for (Future<SearchResult> result : results) { // Visits each submitted task in order.
                matches.add(result.get()); // Waits for the task and collects its result.
            }
            return List.copyOf(matches); // Gives the console the finished results.
        } finally { // Runs even if a worker fails or the main thread is interrupted.
            workers.shutdownNow(); // Stops the worker pool and frees its threads.
        }
    }

    private String generateIncidentId() { // Creates a short ID that continues across restarts.
        long highest = 0; // Starts from zero when there are no short IDs.
        for (String id : incidents.keySet()) { // Checks the IDs already loaded into the app.
            var match = SHORT_ID.matcher(id); // Tests the ID against the short format.
            if (match.matches()) { // Considers numbered IDs and skips old UUIDs.
                try { // Converts the digits to a number.
                    highest = Math.max(highest, Long.parseLong(match.group(1))); // Remembers the largest existing number.
                } catch (NumberFormatException error) { // Handles a number too large for Java's long type.
                    throw new IllegalArgumentException("Saved incident ID is too large: " + id, error); // Explains why a new number cannot be calculated.
                }
            }
        }
        if (highest == Long.MAX_VALUE) { // Checks whether there is room to increase the number.
            throw new IllegalArgumentException("There are no more incident numbers available."); // Prevents integer overflow.
        }
        return String.format(Locale.ROOT, "INC-%03d", highest + 1); // Produces INC-001, INC-002 and later IDs.
    }

    private void saveIncidentChange(RescueIncident incident) throws IOException { // Saves a new or updated incident.
        Map<String, RescueIncident> updated = new LinkedHashMap<>(incidents); // Copies the existing records.
        updated.put(incident.getIncidentId(), incident); // Adds or replaces the changed record in the copy.
        files.saveIncidents(updated.values()); // Writes the new data before changing live records.
        incidents.put(incident.getIncidentId(), incident); // Updates memory after the write succeeds.
    }

    private RescueTeam requireTeam(String teamId) { // Finds a team and raises an error if it is missing.
        RescueTeam team = teams.get(teamId); // Looks up the given ID.
        if (team == null) { // Checks whether a team was found.
            throw new IllegalArgumentException("No rescue team with ID " + teamId + "."); // Explains the lookup failure.
        }
        return team; // Gives the caller the selected team.
    }

    private Map<String, Integer> workloads() { // Calculates each team's current workload.
        Map<String, Integer> counts = new LinkedHashMap<>(); // Stores counts by team ID.
        for (RescueIncident incident : incidents.values()) { // Visits every incident.
            if (incident.getStatus() == IncidentStatus.ASSIGNED) { // Counts active work rather than completed rescues.
                counts.merge(incident.getAssignedTeamId(), 1, Integer::sum); // Adds one to the assigned team's count.
            }
        }
        return counts; // Returns the number of active assignments per team.
    }
}