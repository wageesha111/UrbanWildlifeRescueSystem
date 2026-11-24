package rescue.service;

import java.util.List;

import rescue.exceptions.RescueException;
import rescue.model.RescueIncident;

public class ReportProcessor implements Runnable {
    private final IncidentManager manager;
    private final String[] report; // type, condition, count, location, danger, requirements, contact
    private final List<String> results;

    public ReportProcessor(IncidentManager manager, String[] report, List<String> results) {
        this.manager = manager;
        this.report = report;
        this.results = results;
    }

    @Override
    public void run() {
        String threadName = Thread.currentThread().getName();
        try {
            RescueIncident incident = manager.reportIncident(report[0], report[1], report[2], report[3],
                    report[4], report[5], report[6]);
            results.add(threadName + ": reported " + incident.getIncidentId() + " ("
                    + incident.getPriorityLevel() + ", score " + incident.getPriorityScore() + ")");
        } catch (RescueException e) {
            results.add(threadName + ": REJECTED report for '" + report[3] + "' - " + e.getMessage());
        }
    }
}
