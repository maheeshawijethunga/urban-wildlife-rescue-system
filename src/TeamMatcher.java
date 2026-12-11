import java.util.Collection; // accepts a collection of candidate teams.
import java.util.Comparator; // builds the team ranking rules.
import java.util.List; // returns the teams in ranked order.
import java.util.Map; // looks up a team's workload by ID.

public final class TeamMatcher { // checks team suitability and ranks the matches.
    public List<RescueTeam> findSuitableTeams(RescueIncident incident, // receives the incident to match.
                                              Collection<RescueTeam> teams, Map<String, Integer> workloads) { // Receives teams and workloads.
        return teams.stream() // visits the teams one by one.
                .filter(team -> isEligible(team, incident, workloads.getOrDefault(team.getTeamId(), 0))) // keeps eligible teams.
                .sorted(Comparator.comparing((RescueTeam team) -> !team.getBaseLocation() // starts the location ranking.
                                .equalsIgnoreCase(incident.getDetails().location())) // puts a matching location first.
                        .thenComparingInt(team -> workloads.getOrDefault(team.getTeamId(), 0)) // prefers lower workloads.
                        .thenComparing(RescueTeam::getTeamId)) // uses team ID to break any remaining tie.
                .toList(); // returns the ranked results.
    }

    public boolean isEligible(RescueTeam team, RescueIncident incident, int activeCount) { // tests a team against all requirements.
        return rejectionReason(team, incident, activeCount) == null; // a team is eligible when there is no rejection reason.
    }

    public String rejectionReason(RescueTeam team, RescueIncident incident, int activeCount) { // explains the first failed rule.
        RescueIncident.Details details = incident.getDetails(); // reads the incident's requirements.
        if (team.isUnavailable()) { // checks availability first.
            return "The team is unavailable."; // explains that the team cannot work.
        }
        if (!team.hasCapacity(activeCount)) { // checks whether all assignment slots are in use.
            return "The team is at its incident limit."; // xxplains why the team cannot take more work.
        }
        if (!team.getSupportedCategories().contains(details.animal().getCategory())) { // checks the required animal category.
            return "The team does not handle this animal category."; // explains the category mismatch.
        }
        if (!team.getSkills().containsAll(details.requiredSkills())) { // checks every required skill.
            return "The team is missing a required rescue skill."; // explains the skills mismatch.
        }
        if (!team.getEquipment().containsAll(details.requiredEquipment())) { // checks every required equipment item.
            return "The team is missing required equipment."; // explains the equipment mismatch.
        }
        return null; // indicates that the team passed every check.
    }
}