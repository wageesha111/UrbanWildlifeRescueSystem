package rescue.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import rescue.exceptions.DuplicateIncidentException;
import rescue.exceptions.FileOperationException;
import rescue.exceptions.InvalidStatusException;
import rescue.exceptions.InvalidTeamException;
import rescue.exceptions.MissingEquipmentException;
import rescue.exceptions.RescueException;
import rescue.exceptions.TeamUnavailableException;
import rescue.io.AppLogger;
import rescue.io.FileManager;
import rescue.model.Animal;
import rescue.model.Condition;
import rescue.model.Equipment;
import rescue.model.IncidentStatus;
import rescue.model.RescueIncident;
import rescue.model.RescueTeam;

public class IncidentManager {
    private final List<RescueIncident> incidents = Collections.synchronizedList(new ArrayList<RescueIncident>());
    private final List<RescueTeam> teams = Collections.synchronizedList(new ArrayList<RescueTeam>());
    private int idCounter = 0; // last number used for an incident ID
    private final FileManager fileManager;
    private final PriorityCalculator calculator = new PriorityCalculator();
    private final TeamMatcher matcher = new TeamMatcher();

    public IncidentManager(FileManager fileManager) {
        this.fileManager = fileManager;
    }


    /** Loads teams and incidents from the CSV files */
    public List<String> loadData() throws FileOperationException {
        List<String> messages = new ArrayList<String>();
        fileManager.createSampleFilesIfMissing();

        List<RescueTeam> loadedTeams = fileManager.loadTeams();
        teams.addAll(loadedTeams);
        messages.add("Loaded " + loadedTeams.size() + " rescue team(s).");
        messages.addAll(fileManager.getWarnings());

        List<RescueIncident> loadedIncidents = fileManager.loadIncidents(loadedTeams);
        incidents.addAll(loadedIncidents);
        messages.add("Loaded " + loadedIncidents.size() + " incident(s).");
        messages.addAll(fileManager.getWarnings());

        // continue the ID numbers after the highest existing one
        for (RescueIncident incident : loadedIncidents) {
            String id = incident.getIncidentId();
            if (id.startsWith("INC-")) {
                try {
                    int number = Integer.parseInt(id.substring(4));
                    if (number > idCounter) {
                        idCounter = number;
                    }
                } catch (NumberFormatException e) {
                    // not a number after "INC-", so it does not affect the counter
                }
            }
        }
        for (String m : messages) {
            AppLogger.log("INFO", m);
        }
        return messages;
    }

    private synchronized void saveIncidents() throws FileOperationException {
        fileManager.saveIncidents(getIncidents());
    }

    private synchronized void saveTeams() throws FileOperationException {
        fileManager.saveTeams(getTeams());
    }


    public List<RescueIncident> getIncidents() {
        synchronized (incidents) {
            return new ArrayList<RescueIncident>(incidents);
        }
    }

    public List<RescueTeam> getTeams() {
        synchronized (teams) {
            return new ArrayList<RescueTeam>(teams);
        }
    }

    /** Incidents sorted so that the most urgent come first */
    public List<RescueIncident> getIncidentsByPriority(List<RescueIncident> list) {
        Collections.sort(list, new Comparator<RescueIncident>() {
            @Override
            public int compare(RescueIncident a, RescueIncident b) {
                int byRank = b.getPriorityLevel().getRank() - a.getPriorityLevel().getRank();
                if (byRank != 0) {
                    return byRank;
                }
                int byScore = b.getPriorityScore() - a.getPriorityScore();
                if (byScore != 0) {
                    return byScore;
                }
                return a.getIncidentId().compareTo(b.getIncidentId());
            }
        });
        return list;
    }

    public List<RescueIncident> getPendingIncidents() {
        List<RescueIncident> pending = new ArrayList<RescueIncident>();
        for (RescueIncident i : getIncidents()) {
            if (i.getStatus() == IncidentStatus.PENDING_ASSIGNMENT) {
                pending.add(i);
            }
        }
        return getIncidentsByPriority(pending);
    }

    public RescueIncident findIncident(String id) throws RescueException {
        String wanted = id == null ? "" : id.trim();
        for (RescueIncident i : getIncidents()) {
            if (i.getIncidentId().equalsIgnoreCase(wanted)) {
                return i;
            }
        }
        throw new RescueException("Incident '" + wanted + "' was not found.");
    }

    public RescueTeam findTeam(String id) throws InvalidTeamException {
        String wanted = id == null ? "" : id.trim();
        for (RescueTeam t : getTeams()) {
            if (t.getTeamId().equalsIgnoreCase(wanted)) {
                return t;
            }
        }
        throw new InvalidTeamException("Team '" + wanted + "' was not found.");
    }

    private synchronized String generateIncidentId() {
        idCounter++;
        return "INC-" + String.format("%04d", idCounter);
    }

    private void addIncident(RescueIncident incident) throws DuplicateIncidentException {
        synchronized (incidents) {
            for (RescueIncident existing : incidents) {
                if (existing.getIncidentId().equalsIgnoreCase(incident.getIncidentId())) {
                    throw new DuplicateIncidentException("Incident ID " + incident.getIncidentId() + " already exists.");
                }
            }
            incidents.add(incident);
        }
    }

    /** Validates a report, creates the incident, calculates its priority and saves it. */
    public RescueIncident reportIncident(String type, String condition, String count, String location,
                                         String danger, String requirements, String contact) throws RescueException {
        Animal animal = Animal.create(Validator.animalType(type), Condition.fromString(condition),
                Validator.count(count));
        String validLocation = Validator.location(location);
        boolean immediateDanger = Validator.yesNo(danger);
        List<Equipment> required = Validator.equipmentList(requirements, ",");
        String validContact = Validator.contact(contact);

        RescueIncident incident = new RescueIncident(generateIncidentId(), animal, validLocation,
                immediateDanger, required, validContact);
        calculator.assignPriority(incident);
        addIncident(incident);
        saveIncidents();
        AppLogger.log("INFO", "New incident " + incident.getIncidentId() + " reported: " + incident);
        return incident;
    }

    public void registerTeam(RescueTeam team) throws RescueException {
        synchronized (teams) {
            for (RescueTeam existing : teams) {
                if (existing.getTeamId().equals(team.getTeamId())) {
                    throw new InvalidTeamException("Team ID " + team.getTeamId() + " already exists.");
                }
            }
            teams.add(team);
        }
        saveTeams();
        AppLogger.log("INFO", "Team registered: " + team);
    }

    public List<RescueTeam> searchTeams(RescueIncident incident) {
        return matcher.findSuitableTeams(incident, getTeams());
    }

    public String getRequiredSkill(RescueIncident incident) {
        return matcher.getRequiredSkill(incident.getAnimal().getCondition());
    }


    /** Assigns a team to a pending incident after checking the team. */
    public synchronized void assignTeam(String incidentId, String teamId) throws RescueException {
        RescueIncident incident = findIncident(incidentId);
        if (incident.getStatus() != IncidentStatus.PENDING_ASSIGNMENT) {
            throw new InvalidStatusException("Incident " + incident.getIncidentId()
                    + " is already " + incident.getStatus() + ".");
        }
        RescueTeam team = findTeam(teamId);
        if (!team.isAvailable()) {
            throw new TeamUnavailableException("Team " + team.getTeamId() + " is not available (status "
                    + team.getStatus() + ", workload " + team.getCurrentWorkload() + "/" + team.getMaxIncidents() + ").");
        }
        List<Equipment> missing = team.getMissingEquipment(incident.getSpecialRequirements());
        if (!missing.isEmpty()) {
            throw new MissingEquipmentException("Team " + team.getTeamId()
                    + " does not have the required equipment: " + Equipment.joinNames(missing, ", ") + ".");
        }
        if (!team.canHandle(incident.getAnimal().getType())) {
            throw new InvalidTeamException("Team " + team.getTeamId() + " cannot handle animal type '"
                    + incident.getAnimal().getType() + "'.");
        }
        team.takeIncident();
        incident.setAssignedTeam(team);
        incident.setStatus(IncidentStatus.ASSIGNED);
        saveIncidents();
        saveTeams();
        AppLogger.log("INFO", "Incident " + incident.getIncidentId() + " assigned to team " + team.getTeamId());
    }

    public synchronized void updateStatus(String incidentId, IncidentStatus newStatus) throws RescueException {
        RescueIncident incident = findIncident(incidentId);
        IncidentStatus current = incident.getStatus();
        boolean allowed = (current == IncidentStatus.ASSIGNED && newStatus == IncidentStatus.IN_PROGRESS)
                || (current == IncidentStatus.IN_PROGRESS && newStatus == IncidentStatus.COMPLETED);
        if (!allowed) {
            throw new InvalidStatusException("Cannot change status from " + current + " to " + newStatus + ".");
        }
        incident.setStatus(newStatus);
        if (newStatus == IncidentStatus.COMPLETED) {
            RescueTeam team = incident.getAssignedTeam();
            if (team != null) {
                team.finishIncident(); // the team becomes free again
            }
        }
        saveIncidents();
        saveTeams();
        AppLogger.log("INFO", "Incident " + incident.getIncidentId() + " status changed from "
                + current + " to " + newStatus);
    }


    public List<String> generateReport() throws RescueException {
        List<RescueIncident> all = getIncidents();
        List<RescueIncident> completed = new ArrayList<RescueIncident>();
        List<RescueIncident> pending = new ArrayList<RescueIncident>();
        for (RescueIncident i : all) {
            if (i.getStatus() == IncidentStatus.COMPLETED) {
                completed.add(i);
            } else {
                pending.add(i);
            }
        }
        getIncidentsByPriority(completed);
        getIncidentsByPriority(pending);

        List<String> lines = new ArrayList<String>();
        lines.add("URBAN WILDLIFE RESCUE - INCIDENT REPORT");
        lines.add("Generated: " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        lines.add("Total incidents: " + all.size() + "   Completed: " + completed.size()
                + "   Pending: " + pending.size());
        lines.add("");
        lines.add("COMPLETED INCIDENTS (" + completed.size() + ")");
        if (completed.isEmpty()) {
            lines.add("  None");
        }
        for (RescueIncident i : completed) {
            lines.add("  " + i.getIncidentId() + " | " + i.getAnimal() + " | " + i.getLocation()
                    + " | " + i.getPriorityLevel() + " | team " + i.getAssignedTeamId());
        }
        lines.add("");
        lines.add("PENDING INCIDENTS (" + pending.size() + ")");
        if (pending.isEmpty()) {
            lines.add("  None");
        }
        for (RescueIncident i : pending) {
            String team = i.getAssignedTeamId() == null ? "no team yet" : "team " + i.getAssignedTeamId();
            lines.add("  " + i.getIncidentId() + " | " + i.getAnimal() + " | " + i.getLocation()
                    + " | " + i.getPriorityLevel() + " (" + i.getPriorityScore() + ") | "
                    + i.getStatus() + " | " + team);
        }
        fileManager.saveReport(lines);
        AppLogger.log("INFO", "Report generated: " + fileManager.getReportFile());
        return lines;
    }


    public List<String> processReportsConcurrently(List<String[]> reports) {
        List<String> results = Collections.synchronizedList(new ArrayList<String>());
        List<Thread> threads = new ArrayList<Thread>();
        int number = 1;
        for (String[] report : reports) {
            threads.add(new Thread(new ReportProcessor(this, report, results), "Report-Thread-" + number));
            number++;
        }
        startAndWait(threads);
        synchronized (results) {
            return new ArrayList<String>(results);
        }
    }

    public List<String> calculatePrioritiesConcurrently() throws RescueException {
        List<String> results = Collections.synchronizedList(new ArrayList<String>());
        List<Thread> threads = new ArrayList<Thread>();
        int number = 1;
        for (RescueIncident incident : getIncidents()) {
            threads.add(new Thread(new PriorityTask(calculator, incident, results), "Priority-Thread-" + number));
            number++;
        }
        startAndWait(threads);
        saveIncidents();
        synchronized (results) {
            return new ArrayList<String>(results);
        }
    }

    public List<String> searchTeamsForPendingConcurrently() {
        List<String> results = Collections.synchronizedList(new ArrayList<String>());
        List<RescueTeam> allTeams = getTeams();
        List<Thread> threads = new ArrayList<Thread>();
        int number = 1;
        for (RescueIncident incident : getPendingIncidents()) {
            threads.add(new Thread(new TeamSearchTask(matcher, incident, allTeams, results), "Search-Thread-" + number));
            number++;
        }
        startAndWait(threads);
        synchronized (results) {
            return new ArrayList<String>(results);
        }
    }

    private void startAndWait(List<Thread> threads) {
        for (Thread thread : threads) {
            thread.start();
        }
        for (Thread thread : threads) {
            try {
                thread.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
