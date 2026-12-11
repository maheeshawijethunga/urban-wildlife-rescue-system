import java.util.List; // stores the team's members
import java.util.Set; // stores unique categories, skills and equipment

public final class RescueTeam { // represents a team that can handle rescue incidents.
    private final String teamId;
    private final List<String> members;
    private final Set<AnimalCategory> supportedCategories;
    private final Set<String> skills;
    private final Set<Equipment> equipment;
    private final String baseLocation;
    private final boolean unavailable;
    private final int maxSimultaneousIncidents;

    public RescueTeam(String teamId, List<String> members, Set<AnimalCategory> supportedCategories, // accepts the team identity and members.
                      Set<String> skills, Set<Equipment> equipment, String baseLocation, // accepts capabilities and base location.
                      boolean unavailable, int maxSimultaneousIncidents) {  //accepts availability and capacity.
        this.teamId = Validation.required(teamId, "Team ID"); // Requires a team ID.
        this.members = members.stream().map(name -> Validation.listItem(name, "Team member")).toList(); // cleans and stores names.
        this.supportedCategories = Set.copyOf(supportedCategories); // protects the supported categories.
        if (this.members.isEmpty() || this.supportedCategories.isEmpty()) { // checks that the team has members and a category.
            throw new IllegalArgumentException("Enter at least one member and one animal category."); // explains the missing details.
        }
        this.skills = Set.copyOf(Validation.canonicalSet(skills, "Skill")); // stores normalized skill names.
        this.equipment = Set.copyOf(equipment); // protects the equipment set.
        this.baseLocation = Validation.required(baseLocation, "Team base location"); // requires a base location.
        this.unavailable = unavailable; // saves the selected availability.
        this.maxSimultaneousIncidents = Validation.numberInRange( // validates the team's capacity.
                maxSimultaneousIncidents, 1, Integer.MAX_VALUE, "Team capacity"); // requires at least one assignment slot.
    }

    public String getTeamId() { return teamId; } // gives callers the team ID.
    public List<String> getMembers() { return members; } // gives callers the member names.
    public Set<AnimalCategory> getSupportedCategories() { return supportedCategories; } // gives callers the animal categories.
    public Set<String> getSkills() { return skills; } // gives callers the rescue skills.
    public Set<Equipment> getEquipment() { return equipment; } // gives callers the equipment.
    public String getBaseLocation() { return baseLocation; } // gives callers the base location.
    public boolean isUnavailable() { return unavailable; } // reports whether the team is unavailable.
    public int getMaxSimultaneousIncidents() { return maxSimultaneousIncidents; } // gives callers the maximum workload.

    public boolean hasCapacity(int activeIncidentCount) { // checks whether the team has a free slot.
        return activeIncidentCount < maxSimultaneousIncidents; // returns true while its workload is below capacity.
    }

    public TeamStatus statusFor(int activeIncidentCount) { // calculates the status shown in the console.
        if (unavailable) { // gives the unavailable setting first priority.
            return TeamStatus.UNAVAILABLE; // shows that the team cannot take assignments.
        }
        return activeIncidentCount > 0 ? TeamStatus.ASSIGNED : TeamStatus.AVAILABLE; // shows whether the team has active work.
    }
}