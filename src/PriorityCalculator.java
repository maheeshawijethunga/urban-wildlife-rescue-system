public final class PriorityCalculator { // turns incident details into a score and priority.
    public int calculateScore(RescueIncident.Details details) { // calculates urgency points.
        int conditionScore = switch (details.condition()) { // gives points based on the animal's condition.
            case INJURED -> 4;
            case TRAPPED -> 3;
            case ABANDONED -> 2;
            case DISPLACED -> 1;
        };
        int dangerScore = details.immediateDanger() ? 5 : 0; // adds five points for immediate danger.
        int animalScore = Math.min(details.animalCount(), 3); // counts up to three points for the animals involved.
        return conditionScore + dangerScore + animalScore + details.locationRisk(); // adds all four factors.
    }

    public PriorityLevel classify(int score) { // converts the total score to a priority category.
        if (score >= 11) { // checks the highest threshold first.
            return PriorityLevel.CRITICAL; // Classifies scores of 11 or more as Critical.
        }
        if (score >= 8) { // checks the next threshold.
            return PriorityLevel.HIGH; // Classifies scores of 8–10 as High.
        }
        if (score >= 5) { // Checks the Medium threshold.
            return PriorityLevel.MEDIUM; // Classifies scores of 5–7 as Medium.
        }
        return PriorityLevel.LOW; // Classifies scores below 5 as Low.
    }
}