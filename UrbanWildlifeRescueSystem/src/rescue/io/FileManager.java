package rescue.io;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import rescue.exceptions.DuplicateIncidentException;
import rescue.exceptions.FileOperationException;
import rescue.exceptions.InvalidCSVDataException;
import rescue.exceptions.InvalidPriorityException;
import rescue.exceptions.InvalidTeamException;
import rescue.exceptions.RescueException;
import rescue.model.Animal;
import rescue.model.Condition;
import rescue.model.Equipment;
import rescue.model.IncidentStatus;
import rescue.model.PriorityLevel;
import rescue.model.RescueIncident;
import rescue.model.RescueTeam;
import rescue.model.TeamStatus;
import rescue.service.Validator;

/** Reads and writes the CSV files and the report. */
public class FileManager {
    private static final String INCIDENT_HEADER = "incidentId,animalType,condition,location,animalCount,"
            + "immediateDanger,specialRequirements,reporterContact,priorityScore,priorityLevel,status,assignedTeamId";
    private static final String TEAM_HEADER = "teamId,members,animalTypes,skills,equipment,status,"
            + "maxIncidents,currentWorkload";

    private final String incidentFile;
    private final String teamFile;
    private final String reportFile;
    private final List<String> warnings = new ArrayList<String>();

    public FileManager() {
        this("incidents.csv", "teams.csv", "rescue_report.txt");
    }

    public FileManager(String incidentFile, String teamFile, String reportFile) {
        this.incidentFile = incidentFile;
        this.teamFile = teamFile;
        this.reportFile = reportFile;
    }

    public String getReportFile() {
        return reportFile;
    }

    /** Problems found (and skipped) during the last load. */
    public synchronized List<String> getWarnings() {
        return new ArrayList<String>(warnings);
    }

    // sample data

    public synchronized void createSampleFilesIfMissing() throws FileOperationException {
        if (!new File(teamFile).exists()) {
            List<String> lines = new ArrayList<String>();
            lines.add(TEAM_HEADER);
            lines.add("T01,Nimal|Kasun,bird|mammal,first aid|extraction,animal carrier|climbing equipment,ASSIGNED,2,1");
            lines.add("T02,Sanduni|Ruwan|Dilini,reptile|mammal,extraction|relocation,snake hook|animal carrier,AVAILABLE,2,0");
            lines.add("T03,Amali|Tharindu,bird,first aid|animal care|relocation,animal carrier|net,AVAILABLE,3,0");
            lines.add("T04,Pasan|Chamodi,mammal|reptile|bird,extraction|first aid,climbing equipment|net|animal carrier,UNAVAILABLE,2,0");
            writeLines(teamFile, lines);
        }
        if (!new File(incidentFile).exists()) {
            List<String> lines = new ArrayList<String>();
            lines.add(INCIDENT_HEADER);
            lines.add("INC-0001,bird,injured,Galle Road Colombo 03,1,yes,animal carrier,0771234567,84,CRITICAL,ASSIGNED,T01");
            lines.add("INC-0002,mammal,trapped,Rooftop of Lake View Apartments,2,no,climbing equipment|animal carrier,0712345678,53,HIGH,PENDING_ASSIGNMENT,");
            lines.add("INC-0003,reptile,displaced,Viharamahadevi Park,1,no,,0759876543,24,LOW,COMPLETED,T02");
            writeLines(incidentFile, lines);
        }
    }

    public synchronized List<RescueIncident> loadIncidents(List<RescueTeam> teams) throws FileOperationException {
        warnings.clear();
        List<RescueIncident> list = new ArrayList<RescueIncident>();
        Set<String> ids = new HashSet<String>();
        try (BufferedReader reader = new BufferedReader(new FileReader(incidentFile))) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (lineNumber == 1 || line.trim().isEmpty()) {
                    continue; // header or empty line
                }
                try {
                    RescueIncident incident = parseIncident(line, teams);
                    if (!ids.add(incident.getIncidentId())) {
                        throw new DuplicateIncidentException("Duplicate incident ID " + incident.getIncidentId());
                    }
                    list.add(incident);
                } catch (RescueException e) {
                    warnings.add(incidentFile + " line " + lineNumber + ": " + e.getMessage());
                }
            }
        } catch (IOException e) {
            throw new FileOperationException("Could not read " + incidentFile + ": " + e.getMessage(), e);
        }
        return list;
    }

    private RescueIncident parseIncident(String line, List<RescueTeam> teams) throws RescueException {
        String[] p = line.split(",", -1);
        if (p.length != 12) {
            throw new InvalidCSVDataException("expected 12 fields but found " + p.length);
        }
        if (p[0].trim().isEmpty()) {
            throw new InvalidCSVDataException("incident ID is empty");
        }
        Animal animal = Animal.create(Validator.animalType(p[1]), Condition.fromString(p[2]), Validator.count(p[4]));
        boolean danger = Validator.yesNo(p[5]);
        List<Equipment> required = Validator.equipmentList(p[6], "\\|");
        String contact = Validator.contact(p[7]);
        int score;
        try {
            score = Integer.parseInt(p[8].trim());
        } catch (NumberFormatException e) {
            throw new InvalidCSVDataException("priority score '" + p[8] + "' is not a number");
        }
        if (score < 0 || score > 100) {
            throw new InvalidPriorityException("Priority score " + score + " is outside the range 0-100.");
        }
        PriorityLevel level = PriorityLevel.fromString(p[9]);
        IncidentStatus status = IncidentStatus.fromString(p[10]);
        String teamId = p[11].trim().isEmpty() ? null : p[11].trim().toUpperCase();
        if (status != IncidentStatus.PENDING_ASSIGNMENT && teamId == null) {
            throw new InvalidCSVDataException("incident " + p[0] + " has status " + status + " but no team ID");
        }
        RescueTeam team = null;
        if (teamId != null) {
            team = findTeam(teams, teamId);
            if (team == null) {
                throw new InvalidCSVDataException("incident " + p[0] + " has an unknown team ID " + teamId);
            }
        }
        return new RescueIncident(p[0], animal, p[3], danger, required, contact, score, level, status, team);
    }

    private RescueTeam findTeam(List<RescueTeam> teams, String teamId) {
        for (RescueTeam t : teams) {
            if (t.getTeamId().equals(teamId)) {
                return t;
            }
        }
        return null;
    }

    public synchronized List<RescueTeam> loadTeams() throws FileOperationException {
        warnings.clear();
        List<RescueTeam> list = new ArrayList<RescueTeam>();
        Set<String> ids = new HashSet<String>();
        try (BufferedReader reader = new BufferedReader(new FileReader(teamFile))) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (lineNumber == 1 || line.trim().isEmpty()) {
                    continue;
                }
                try {
                    RescueTeam team = parseTeam(line);
                    if (!ids.add(team.getTeamId())) {
                        throw new InvalidTeamException("Duplicate team ID " + team.getTeamId());
                    }
                    list.add(team);
                } catch (RescueException e) {
                    warnings.add(teamFile + " line " + lineNumber + ": " + e.getMessage());
                }
            }
        } catch (IOException e) {
            throw new FileOperationException("Could not read " + teamFile + ": " + e.getMessage(), e);
        }
        return list;
    }

    private RescueTeam parseTeam(String line) throws RescueException {
        String[] p = line.split(",", -1);
        if (p.length != 8) {
            throw new InvalidCSVDataException("expected 8 fields but found " + p.length);
        }
        int max;
        int workload;
        try {
            max = Integer.parseInt(p[6].trim());
            workload = Integer.parseInt(p[7].trim());
        } catch (NumberFormatException e) {
            throw new InvalidCSVDataException("team " + p[0] + " has a non-numeric workload value");
        }
        return new RescueTeam(Validator.teamId(p[0]), Validator.splitList(p[1], "\\|"),
                Validator.splitList(p[2], "\\|"), Validator.splitList(p[3], "\\|"),
                Validator.equipmentList(p[4], "\\|"), TeamStatus.fromString(p[5]), max, workload);
    }

    public synchronized void saveIncidents(List<RescueIncident> incidents) throws FileOperationException {
        List<String> lines = new ArrayList<String>();
        lines.add(INCIDENT_HEADER);
        for (RescueIncident i : incidents) {
            lines.add(i.getIncidentId() + ","
                    + i.getAnimal().getType() + ","
                    + i.getAnimal().getCondition() + ","
                    + clean(i.getLocation()) + ","
                    + i.getAnimal().getCount() + ","
                    + (i.isImmediateDanger() ? "yes" : "no") + ","
                    + (i.getSpecialRequirements().isEmpty() ? "" : Equipment.joinNames(i.getSpecialRequirements(), "|")) + ","
                    + clean(i.getReporterContact()) + ","
                    + i.getPriorityScore() + ","
                    + i.getPriorityLevel() + ","
                    + i.getStatus() + ","
                    + (i.getAssignedTeamId() == null ? "" : i.getAssignedTeamId()));
        }
        writeLines(incidentFile, lines);
    }

    public synchronized void saveTeams(List<RescueTeam> teams) throws FileOperationException {
        List<String> lines = new ArrayList<String>();
        lines.add(TEAM_HEADER);
        for (RescueTeam t : teams) {
            lines.add(t.getTeamId() + ","
                    + clean(String.join("|", t.getMembers())) + ","
                    + String.join("|", t.getAnimalTypes()) + ","
                    + clean(String.join("|", t.getSkills())) + ","
                    + (t.getEquipment().isEmpty() ? "" : Equipment.joinNames(t.getEquipment(), "|")) + ","
                    + t.getStatus() + ","
                    + t.getMaxIncidents() + ","
                    + t.getCurrentWorkload());
        }
        writeLines(teamFile, lines);
    }

    /** Writes the report file */
    public synchronized void saveReport(List<String> lines) throws FileOperationException {
        writeLines(reportFile, lines);
    }

    private String clean(String text) {
        return text.replace(",", ";").replace("\n", " ").replace("\r", " ");
    }

    private void writeLines(String fileName, List<String> lines) throws FileOperationException {
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(fileName))) {
            for (String line : lines) {
                writer.write(line);
                writer.newLine();
            }
        } catch (IOException e) {
            throw new FileOperationException("Could not write " + fileName + ": " + e.getMessage(), e);
        }
    }
}
