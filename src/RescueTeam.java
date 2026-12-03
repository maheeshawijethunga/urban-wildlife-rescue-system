import java.util.List;
import java.util.Set;

public final class RescueTeam {
    private final String teamId;
    private final List<String> members;
    private final Set<AnimalCategory> supportedCategories;
    private final Set<String> skills;
    private final Set<Equipment> equipment;
    private final String baseLocation;
    private final boolean unavailable;
    private final int maxSimultaneousIncidents;

    public RescueTeam(String teamId, List<String> members,
                      Set<AnimalCategory> supportedCategories,
                      Set<String> skills, Set<Equipment> equipment,
                      String baseLocation, boolean unavailable,
                      int maxSimultaneousIncidents) {
        this.teamId = Validation.required(teamId, "Team ID");
        this.members = members.stream()
                .map(name -> Validation.listItem(name, "Team member"))
                .toList();
        this.supportedCategories = Set.copyOf(supportedCategories);

        if (this.members.isEmpty() || this.supportedCategories.isEmpty()) {
            throw new IllegalArgumentException(
                    "Enter at least one member and one animal category.");
        }

        this.skills = Set.copyOf(Validation.canonicalSet(skills, "Skill"));
        this.equipment = Set.copyOf(equipment);
        this.baseLocation = Validation.required(baseLocation, "Team base location");
        this.unavailable = unavailable;
        this.maxSimultaneousIncidents = Validation.numberInRange(
                maxSimultaneousIncidents, 1, Integer.MAX_VALUE, "Team capacity");
    }

    public String getTeamId() {
        return teamId;
    }

    public List<String> getMembers() {
        return members;
    }

    public Set<AnimalCategory> getSupportedCategories() {
        return supportedCategories;
    }

    public Set<String> getSkills() {
        return skills;
    }

    public Set<Equipment> getEquipment() {
        return equipment;
    }

    public String getBaseLocation() {
        return baseLocation;
    }

    public boolean isUnavailable() {
        return unavailable;
    }

    public int getMaxSimultaneousIncidents() {
        return maxSimultaneousIncidents;
    }

    public boolean hasCapacity(int activeIncidentCount) {
        return activeIncidentCount < maxSimultaneousIncidents;
    }

    public TeamStatus statusFor(int activeIncidentCount) {
        if (unavailable) {
            return TeamStatus.UNAVAILABLE;
        }
        return activeIncidentCount > 0 ? TeamStatus.ASSIGNED : TeamStatus.AVAILABLE;
    }
}