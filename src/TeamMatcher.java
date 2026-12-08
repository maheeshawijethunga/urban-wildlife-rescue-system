import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class TeamMatcher {
    public List<RescueTeam> findSuitableTeams(
            RescueIncident incident,
            Collection<RescueTeam> teams,
            Map<String, Integer> workloads
    ) {
        return teams.stream()
                .filter(team -> isEligible(
                        team, incident, workloads.getOrDefault(team.getTeamId(), 0)))
                .sorted(Comparator
                        .comparing((RescueTeam team) -> !team.getBaseLocation()
                                .equalsIgnoreCase(incident.getDetails().location()))
                        .thenComparingInt(team -> workloads.getOrDefault(team.getTeamId(), 0))
                        .thenComparing(RescueTeam::getTeamId))
                .toList();
    }

    public boolean isEligible(RescueTeam team, RescueIncident incident, int activeCount) {
        return rejectionReason(team, incident, activeCount) == null;
    }

    public String rejectionReason(RescueTeam team, RescueIncident incident, int activeCount) {
        RescueIncident.Details details = incident.getDetails();

        if (team.isUnavailable()) {
            return "The team is unavailable.";
        }
        if (!team.hasCapacity(activeCount)) {
            return "The team is at its incident limit.";
        }
        if (!team.getSupportedCategories().contains(details.animal().getCategory())) {
            return "The team does not handle this animal category.";
        }
        if (!team.getSkills().containsAll(details.requiredSkills())) {
            return "The team is missing a required rescue skill.";
        }
        if (!team.getEquipment().containsAll(details.requiredEquipment())) {
            return "The team is missing required equipment.";
        }
        return null;
    }
}