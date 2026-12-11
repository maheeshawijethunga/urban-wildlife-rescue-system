import java.util.Set; // Stores unique skills, equipment and status options.

public final class RescueIncident { // Holds one animal rescue report and its current state.
    public record Details( // Groups the facts entered by the reporter.
                           Animal animal,
                           AnimalCondition condition,
                           String description,
                           String location,
                           int locationRisk,
                           int animalCount,
                           boolean immediateDanger,
                           String reporterEmail,
                           String reporterPhone,
                           Set<String> requiredSkills,
                           Set<Equipment> requiredEquipment
    ) { // starts the Details record body.
        public Details { // validates and prepares details during construction.
            Validation.nonNull(animal, "Animal");
            Validation.nonNull(condition, "Animal condition");
            description = Validation.optional(description, "Description");
            location = Validation.required(location, "Location");
            reporterEmail = Validation.storedEmail(reporterEmail);
            reporterPhone = Validation.storedPhone(reporterPhone);
            if (reporterEmail.isEmpty() && reporterPhone.isEmpty()) { // Checks for a record with no contact at all.
                throw new IllegalArgumentException("Reporter contact details are required."); // Rejects the record.
            }
            Validation.numberInRange(locationRisk, 0, 3, "Location risk");
            Validation.numberInRange(animalCount, 1, Integer.MAX_VALUE, "Animal count");
            requiredSkills = Set.copyOf(Validation.canonicalSet(requiredSkills, "Required skill"));
            requiredEquipment = Set.copyOf(requiredEquipment);
        }
    }

    private final String incidentId;
    private final Details details;
    private final int priorityScore;
    private final PriorityLevel priority;
    private final IncidentStatus status;
    private final String assignedTeamId;

    public RescueIncident(String incidentId, Details details, int priorityScore, // accepts the incident identity and details.
                          PriorityLevel priority, IncidentStatus status, String assignedTeamId) { // accepts the priority and assignment.
        this.incidentId = Validation.required(incidentId, "Incident ID"); // checks and stores the ID.
        this.details = Validation.nonNull(details, "Incident details"); // stores the validated details.
        this.priorityScore = Validation.numberInRange(priorityScore, 0, Integer.MAX_VALUE, "Priority score"); // rejects negative scores.
        this.priority = Validation.nonNull(priority, "Priority level"); // requires a priority category.
        this.status = Validation.nonNull(status, "Incident status"); // requires a current status.
        this.assignedTeamId = Validation.optional(assignedTeamId, "Assigned team ID"); // allows no team when the incident is pending.
        boolean pending = status == IncidentStatus.PENDING_ASSIGNMENT; // identifies an incident that still needs a team.
        if (pending != this.assignedTeamId.isEmpty()) { // checks that the team ID agrees with the status.
            throw new IllegalArgumentException("The incident status and assigned team do not agree."); // rejects an inconsistent record.
        }
    }

    public String getIncidentId() { return incidentId; }
    public Details getDetails() { return details; }
    public int getPriorityScore() { return priorityScore; }
    public PriorityLevel getPriority() { return priority; }
    public IncidentStatus getStatus() { return status; }
    public String getAssignedTeamId() { return assignedTeamId; }

    public RescueIncident assignTo(String teamId) { // builds the assigned version of a pending incident.
        if (status != IncidentStatus.PENDING_ASSIGNMENT) { // checks that the incident still needs a team.
            throw new IllegalArgumentException("Only pending incidents can be assigned."); // Blocks another assignment.
        }
        return new RescueIncident(incidentId, details, priorityScore, priority, // keeps the original details and priority.
                IncidentStatus.ASSIGNED, Validation.required(teamId, "Team ID")); // attaches the team and new status.
    }

    public Set<IncidentStatus> allowedStatusChanges() { // Lists the status changes available for this incident.
        return status == IncidentStatus.ASSIGNED ? Set.of(IncidentStatus.COMPLETED) : Set.of(); // Allows completion after assignment.
    }

    public RescueIncident updateStatus(IncidentStatus newStatus) { // Builds a copy with an updated status.
        if (!allowedStatusChanges().contains(newStatus)) { // Checks whether the requested change is allowed.
            throw new IllegalArgumentException("That status change is not allowed."); // Rejects an invalid change.
        }
        return new RescueIncident(incidentId, details, priorityScore, priority, newStatus, assignedTeamId); // Keeps the original team link.
    }
}