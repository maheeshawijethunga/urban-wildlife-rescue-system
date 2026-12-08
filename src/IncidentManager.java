import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class IncidentManager {
    public record SearchResult(String incidentId, List<RescueTeam> teams, String workerName) {}

    private final Map<String, RescueIncident> incidents = new LinkedHashMap<>();
    private final Map<String, RescueTeam> teams = new LinkedHashMap<>();
    private final PriorityCalculator calculator = new PriorityCalculator();
    private final TeamMatcher matcher = new TeamMatcher();
    private final FileManager files;

    public IncidentManager(FileManager files) {
        this.files = files;
    }

    public void loadRecords() throws IOException {
        Map<String, RescueTeam> loadedTeams = new LinkedHashMap<>();
        Map<String, RescueIncident> loadedIncidents = new LinkedHashMap<>();

        for (RescueTeam team : files.loadTeams()) {
            if (loadedTeams.putIfAbsent(team.getTeamId(), team) != null) {
                throw new IOException("Duplicate team ID: " + team.getTeamId());
            }
        }

        Map<String, Integer> active = new LinkedHashMap<>();
        for (RescueIncident incident : files.loadIncidents()) {
            String id = incident.getIncidentId();
            String teamId = incident.getAssignedTeamId();

            if (loadedIncidents.putIfAbsent(id, incident) != null) {
                throw new IOException("Duplicate incident ID: " + id);
            }
            if (!teamId.isEmpty() && !loadedTeams.containsKey(teamId)) {
                throw new IOException("Unknown team " + teamId + " in incident " + id + ".");
            }
            if (incident.getStatus() == IncidentStatus.ASSIGNED) {
                RescueTeam team = loadedTeams.get(teamId);
                int activeCount = active.merge(teamId, 1, Integer::sum);
                if (activeCount > team.getMaxSimultaneousIncidents()) {
                    throw new IOException("Saved assignments exceed team " + teamId + "'s capacity.");
                }
            }
            if (calculator.classify(incident.getPriorityScore()) != incident.getPriority()) {
                throw new IOException("Invalid priority score/category pair in incident " + id + ".");
            }
        }

        teams.clear();
        teams.putAll(loadedTeams);
        incidents.clear();
        incidents.putAll(loadedIncidents);
    }

    public RescueIncident reportIncident(RescueIncident.Details details) throws IOException {
        int score = calculator.calculateScore(details);
        RescueIncident incident = new RescueIncident(
                generateIncidentId(), details, score, calculator.classify(score),
                IncidentStatus.PENDING_ASSIGNMENT, "");
        saveIncidentChange(incident);
        return incident;
    }

    public RescueIncident viewIncident(String incidentId) {
        RescueIncident incident = incidents.get(incidentId);
        if (incident == null) {
            throw new IllegalArgumentException("No incident with ID " + incidentId + ".");
        }
        return incident;
    }

    public List<RescueIncident> listIncidents() {
        return incidents.values().stream()
                .sorted(Comparator.comparing(RescueIncident::getPriority)
                        .thenComparing(Comparator
                                .comparingInt(RescueIncident::getPriorityScore).reversed()))
                .toList();
    }

    public List<RescueIncident> listAssignedIncidents(String teamId) {
        requireTeam(teamId);
        return listIncidents().stream()
                .filter(incident -> incident.getStatus() == IncidentStatus.ASSIGNED
                        && incident.getAssignedTeamId().equals(teamId))
                .toList();
    }

    public void registerTeam(RescueTeam team) throws IOException {
        if (teams.containsKey(team.getTeamId())) {
            throw new IllegalArgumentException("That team ID already exists.");
        }

        List<RescueTeam> updated = new ArrayList<>(teams.values());
        updated.add(team);
        files.saveTeams(updated);
        teams.put(team.getTeamId(), team);
    }

    public List<RescueTeam> searchAvailableTeams(String incidentId) {
        RescueIncident incident = viewIncident(incidentId);
        if (incident.getStatus() != IncidentStatus.PENDING_ASSIGNMENT) {
            throw new IllegalArgumentException("Select a pending incident.");
        }
        return matcher.findSuitableTeams(incident, teams.values(), workloads());
    }

    public void assignTeam(String incidentId, String teamId) throws IOException {
        RescueIncident incident = viewIncident(incidentId);
        RescueTeam team = requireTeam(teamId);
        String reason = matcher.rejectionReason(team, incident, activeCount(teamId));
        if (reason != null) {
            throw new IllegalArgumentException(reason);
        }
        saveIncidentChange(incident.assignTo(teamId));
    }

    public void updateIncidentStatus(String incidentId, String teamId, IncidentStatus status)
            throws IOException {
        RescueIncident incident = viewIncident(incidentId);
        requireTeam(teamId);
        if (!teamId.equals(incident.getAssignedTeamId())) {
            throw new IllegalArgumentException("Only the assigned team can update this incident.");
        }
        saveIncidentChange(incident.updateStatus(status));
    }

    public int activeCount(String teamId) {
        return workloads().getOrDefault(teamId, 0);
    }

    public String generateRescueReport() {
        StringBuilder report = new StringBuilder();

        for (IncidentStatus status : IncidentStatus.values()) {
            List<RescueIncident> group = listIncidents().stream()
                    .filter(incident -> incident.getStatus() == status)
                    .toList();

            report.append(status).append(" (").append(group.size()).append(")\n");
            for (RescueIncident incident : group) {
                report.append(String.format("%s | %s | %s | %s%n",
                        incident.getIncidentId(),
                        incident.getDetails().animal().getCategory(),
                        incident.getDetails().location(),
                        incident.getPriority()));
            }
        }
        return report.toString();
    }

    public Path saveRescueReport(String report) throws IOException {
        return files.saveReport(report);
    }

    public List<SearchResult> searchPendingConcurrently()
            throws InterruptedException, ExecutionException {
        List<RescueIncident> pending = listIncidents().stream()
                .filter(incident -> incident.getStatus() == IncidentStatus.PENDING_ASSIGNMENT)
                .toList();

        if (pending.isEmpty()) {
            return List.of();
        }

        // Workers read snapshots. Assignments and CSV writes stay in the main workflow.
        List<RescueTeam> teamSnapshot = List.copyOf(teams.values());
        Map<String, Integer> workloadSnapshot = Map.copyOf(workloads());
        ExecutorService workers = Executors.newFixedThreadPool(Math.min(2, pending.size()));

        try {
            List<Future<SearchResult>> results = new ArrayList<>();
            for (RescueIncident incident : pending) {
                results.add(workers.submit(() -> new SearchResult(
                        incident.getIncidentId(),
                        matcher.findSuitableTeams(incident, teamSnapshot, workloadSnapshot),
                        Thread.currentThread().getName()
                )));
            }

            List<SearchResult> matches = new ArrayList<>();
            for (Future<SearchResult> result : results) {
                matches.add(result.get());
            }
            return List.copyOf(matches);
        } finally {
            workers.shutdownNow();
        }
    }

    private String generateIncidentId() {
        String id;
        do {
            id = "INC-" + UUID.randomUUID();
        } while (incidents.containsKey(id));
        return id;
    }

    private void saveIncidentChange(RescueIncident incident) throws IOException {
        Map<String, RescueIncident> updated = new LinkedHashMap<>(incidents);
        updated.put(incident.getIncidentId(), incident);

        // Update memory only after the file write succeeds.
        files.saveIncidents(updated.values());
        incidents.put(incident.getIncidentId(), incident);
    }

    private RescueTeam requireTeam(String teamId) {
        RescueTeam team = teams.get(teamId);
        if (team == null) {
            throw new IllegalArgumentException("No rescue team with ID " + teamId + ".");
        }
        return team;
    }

    private Map<String, Integer> workloads() {
        Map<String, Integer> counts = new LinkedHashMap<>();

        for (RescueIncident incident : incidents.values()) {
            if (incident.getStatus() == IncidentStatus.ASSIGNED) {
                counts.merge(incident.getAssignedTeamId(), 1, Integer::sum);
            }
        }
        return counts;
    }
}