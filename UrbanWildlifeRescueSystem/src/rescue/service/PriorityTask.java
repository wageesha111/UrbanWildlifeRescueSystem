package rescue.service;

import java.util.List;

import rescue.exceptions.InvalidPriorityException;
import rescue.model.RescueIncident;

public class PriorityTask implements Runnable {
    private final PriorityCalculator calculator;
    private final RescueIncident incident;
    private final List<String> results;

    public PriorityTask(PriorityCalculator calculator, RescueIncident incident, List<String> results) {
        this.calculator = calculator;
        this.incident = incident;
        this.results = results;
    }

    @Override
    public void run() {
        String threadName = Thread.currentThread().getName();
        int oldScore = incident.getPriorityScore();
        try {
            calculator.assignPriority(incident);
            results.add(threadName + ": " + incident.getIncidentId() + " score " + oldScore + " -> "
                    + incident.getPriorityScore() + " (" + incident.getPriorityLevel() + ")");
        } catch (InvalidPriorityException e) {
            results.add(threadName + ": " + incident.getIncidentId() + " - " + e.getMessage());
        }
    }
}
