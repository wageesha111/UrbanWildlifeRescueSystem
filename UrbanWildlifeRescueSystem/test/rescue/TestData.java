package rescue;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import rescue.exceptions.RescueException;
import rescue.io.FileManager;
import rescue.model.Animal;
import rescue.model.Condition;
import rescue.model.Equipment;
import rescue.model.RescueIncident;
import rescue.model.RescueTeam;
import rescue.service.IncidentManager;

/** Helper methods that build test objects, so each test stays short and easy to read. */
public class TestData {
    public static final String INCIDENT_HEADER = "incidentId,animalType,condition,location,animalCount,"
            + "immediateDanger,specialRequirements,reporterContact,priorityScore,priorityLevel,status,assignedTeamId";
    public static final String TEAM_HEADER = "teamId,members,animalTypes,skills,equipment,status,"
            + "maxIncidents,currentWorkload";

    /** Makes a list from comma separated words, e.g. list("bird", "mammal"). */
    public static List<String> list(String... items) {
        return new ArrayList<String>(Arrays.asList(items));
    }

    public static List<Equipment> equipment(String... names) {
        List<Equipment> result = new ArrayList<Equipment>();
        for (String name : names) {
            result.add(new Equipment(name));
        }
        return result;
    }

    /** A new team that is available or unavailable, with no workload yet. */
    public static RescueTeam team(String id, List<String> animals, List<String> skills,
                                  List<Equipment> equipment, boolean available, int maxIncidents)
            throws RescueException {
        return new RescueTeam(id, list("Member A", "Member B"), animals, skills, equipment, available, maxIncidents);
    }

    /** A new incident with status PENDING_ASSIGNMENT. */
    public static RescueIncident incident(String id, String type, Condition condition, int count, String location,
                                          boolean danger, List<Equipment> requirements) throws RescueException {
        Animal animal = Animal.create(type, condition, count);
        return new RescueIncident(id, animal, location, danger, requirements, "0771234567");
    }

    /** Creates a new empty folder for test files, so tests never touch the real CSV files. */
    public static File tempFolder() throws IOException {
        return Files.createTempDirectory("rescue-test").toFile();
    }

    public static void writeFile(File file, String header, String... rows) throws IOException {
        try (FileWriter writer = new FileWriter(file)) {
            writer.write(header + "\n");
            for (String row : rows) {
                writer.write(row + "\n");
            }
        }
    }

    /** An IncidentManager that uses the given team rows and an empty incident file in a temp folder. */
    public static IncidentManager managerWithTeams(File folder, String... teamRows) throws Exception {
        File incidents = new File(folder, "incidents.csv");
        File teams = new File(folder, "teams.csv");
        writeFile(incidents, INCIDENT_HEADER);
        writeFile(teams, TEAM_HEADER, teamRows);
        FileManager fileManager = new FileManager(incidents.getPath(), teams.getPath(),
                new File(folder, "report.txt").getPath());
        IncidentManager manager = new IncidentManager(fileManager);
        manager.loadData();
        return manager;
    }
}
