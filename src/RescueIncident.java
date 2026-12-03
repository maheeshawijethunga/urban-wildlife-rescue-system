import java.util.Set;

public final class RescueIncident {
    public record Details(
            Animal animal,
            AnimalCondition condition,
            String description,
            String location,
            int locationRisk,
            int animalCount,
            boolean immediateDanger,
            String reporterContact,
            Set<String> requiredSkills,
            Set<Equipment> requiredEquipment
    ) {
        public Details {
            Validation.nonNull(animal, "Animal");
            Validation.nonNull(condition, "Animal condition");
            description = Validation.optional(description, "Description");
            location = Validation.required(location, "Location");
            reporterContact = Validation.reporterContact(reporterContact);
            Validation.numberInRange(locationRisk, 0, 3, "Location risk");
            Validation.numberInRange(animalCount, 1, Integer.MAX_VALUE, "Animal count");
            requiredSkills = Set.copyOf(
                    Validation.canonicalSet(requiredSkills, "Required skill"));
            requiredEquipment = Set.copyOf(requiredEquipment);
        }
    }

    private final String incidentId;
    private final Details details;
    private final int priorityScore;
    private final PriorityLevel priority;
    private final IncidentStatus status;
    private final String assignedTeamId;

    public RescueIncident(String incidentId, Details details, int priorityScore,
                          PriorityLevel priority, IncidentStatus status, String assignedTeamId) {
        this.incidentId = Validation.required(incidentId, "Incident ID");
        this.details = Validation.nonNull(details, "Incident details");
        this.priorityScore = Validation.numberInRange(
                priorityScore, 0, Integer.MAX_VALUE, "Priority score");
        this.priority = Validation.nonNull(priority, "Priority level");
        this.status = Validation.nonNull(status, "Incident status");
        this.assignedTeamId = Validation.optional(assignedTeamId, "Assigned team ID");

        if ((status == IncidentStatus.PENDING_ASSIGNMENT) != this.assignedTeamId.isEmpty()) {
            throw new IllegalArgumentException(
                    "The incident status and assigned team do not agree.");
        }
    }

    public String getIncidentId() {
        return incidentId;
    }

    public Details getDetails() {
        return details;
    }

    public int getPriorityScore() {
        return priorityScore;
    }

    public PriorityLevel getPriority() {
        return priority;
    }

    public IncidentStatus getStatus() {
        return status;
    }

    public String getAssignedTeamId() {
        return assignedTeamId;
    }

    public RescueIncident assignTo(String teamId) {
        if (status != IncidentStatus.PENDING_ASSIGNMENT) {
            throw new IllegalArgumentException("Only pending incidents can be assigned.");
        }

        return new RescueIncident(
                incidentId, details, priorityScore, priority,
                IncidentStatus.ASSIGNED, Validation.required(teamId, "Team ID"));
    }

    public Set<IncidentStatus> allowedStatusChanges() {
        return status == IncidentStatus.ASSIGNED
                ? Set.of(IncidentStatus.COMPLETED)
                : Set.of();
    }

    public RescueIncident updateStatus(IncidentStatus newStatus) {
        if (!allowedStatusChanges().contains(newStatus)) {
            throw new IllegalArgumentException("That status change is not allowed.");
        }

        return new RescueIncident(
                incidentId, details, priorityScore, priority, newStatus, assignedTeamId);
    }
}