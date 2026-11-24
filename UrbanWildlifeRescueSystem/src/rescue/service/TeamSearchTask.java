package rescue.service;

import java.util.List;

import rescue.model.RescueIncident;
import rescue.model.RescueTeam;

public class TeamSearchTask implements Runnable {
    private final TeamMatcher matcher;
    private final RescueIncident incident;
    private final List<RescueTeam> teams;
    private final List<String> results;

    public TeamSearchTask(TeamMatcher matcher, RescueIncident incident, List<RescueTeam> teams, List<String> results) {
        this.matcher = matcher;
        this.incident = incident;
        this.teams = teams;
        this.results = results;
    }

    @Override
    public void run() {
        String threadName = Thread.currentThread().getName();
        List<RescueTeam> found = matcher.findSuitableTeams(incident, teams);
        String text;
        if (found.isEmpty()) {
            text = "no suitable team - stays PENDING_ASSIGNMENT";
        } else {
            text = "suitable teams:";
            for (RescueTeam team : found) {
                text = text + " " + team.getTeamId();
            }
        }
        results.add(threadName + ": " + incident.getIncidentId() + " [" + incident.getPriorityLevel() + "] -> " + text);
    }
}
