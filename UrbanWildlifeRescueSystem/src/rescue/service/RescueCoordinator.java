package rescue.service;

import java.util.List;

import rescue.exceptions.RescueException;
import rescue.io.AppLogger;
import rescue.model.RescueTeam;

public class RescueCoordinator {
    private final String name;
    private final IncidentManager manager;

    public RescueCoordinator(String name, IncidentManager manager) {
        this.name = name;
        this.manager = manager;
    }

    public String getName() {
        return name;
    }

    public List<RescueTeam> searchAvailableTeams(String incidentId) throws RescueException {
        return manager.searchTeams(manager.findIncident(incidentId));
    }

    public void assignTeam(String incidentId, String teamId) throws RescueException {
        manager.assignTeam(incidentId, teamId);
        AppLogger.log("INFO", "Coordinator " + name + " assigned team " + teamId + " to " + incidentId);
    }

    public void registerTeam(RescueTeam team) throws RescueException {
        manager.registerTeam(team);
        AppLogger.log("INFO", "Coordinator " + name + " registered team " + team.getTeamId());
    }

    public List<String> generateReport() throws RescueException {
        return manager.generateReport();
    }
}
