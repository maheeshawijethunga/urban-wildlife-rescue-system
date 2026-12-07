public final class PriorityCalculator {
    public int calculateScore(RescueIncident.Details details) {
        int conditionScore = switch (details.condition()) {
            case INJURED -> 4;
            case TRAPPED -> 3;
            case ABANDONED -> 2;
            case DISPLACED -> 1;
        };

        int dangerScore = details.immediateDanger() ? 5 : 0;
        return conditionScore + dangerScore
                + Math.min(details.animalCount(), 3) + details.locationRisk();
    }

    public PriorityLevel classify(int score) {
        if (score >= 11) {
            return PriorityLevel.CRITICAL;
        }
        if (score >= 8) {
            return PriorityLevel.HIGH;
        }
        if (score >= 5) {
            return PriorityLevel.MEDIUM;
        }
        return PriorityLevel.LOW;
    }
}