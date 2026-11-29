package rescue.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Test;

import rescue.TestData;
import rescue.exceptions.FileOperationException;
import rescue.model.RescueIncident;
import rescue.model.RescueTeam;

/** File integrity tests (brief feature 5 and exception 6f/6g). */
public class FileManagerTest {
    private File folder;
    private File incidents;
    private File teams;
    private FileManager files;

    @Before
    public void setUp() throws Exception {
        folder = TestData.tempFolder();
        incidents = new File(folder, "incidents.csv");
        teams = new File(folder, "teams.csv");
        files = new FileManager(incidents.getPath(), teams.getPath(), new File(folder, "report.txt").getPath());
    }

    private List<RescueTeam> oneTeam() throws Exception {
        TestData.writeFile(teams, TestData.TEAM_HEADER, "T10,Ana|Ben,bird,first aid,animal carrier,AVAILABLE,2,1");
        return files.loadTeams();
    }

    /** FT-01: when the CSV files are missing, sample files are created. */
    @Test
    public void missingFilesAreCreated() throws Exception {
        files.createSampleFilesIfMissing();
        assertTrue(incidents.exists());
        assertTrue(teams.exists());
        assertEquals(4, files.loadTeams().size());
    }

    /** FT-02 (brief 6f): a row with the wrong number of fields is skipped with a warning; good rows are kept. */
    @Test
    public void rowWithWrongFieldCountIsSkipped() throws Exception {
        List<RescueTeam> teamList = oneTeam();
        TestData.writeFile(incidents, TestData.INCIDENT_HEADER,
                "INC-0001,bird,INJURED,Galle Road,1,yes,,0771234567,84,CRITICAL,PENDING_ASSIGNMENT,",
                "INC-0002,bird,INJURED,missing fields");
        List<RescueIncident> loaded = files.loadIncidents(teamList);
        assertEquals(1, loaded.size());
        assertEquals(1, files.getWarnings().size());
        assertTrue(files.getWarnings().get(0).contains("line 3"));
    }

    /** FT-03 (brief 6a, 6f): a row with an invalid animal type is skipped. */
    @Test
    public void rowWithInvalidAnimalIsSkipped() throws Exception {
        List<RescueTeam> teamList = oneTeam();
        TestData.writeFile(incidents, TestData.INCIDENT_HEADER,
                "INC-0001,fish,INJURED,Lake,1,no,,0771234567,40,MEDIUM,PENDING_ASSIGNMENT,");
        assertEquals(0, files.loadIncidents(teamList).size());
        assertEquals(1, files.getWarnings().size());
    }

    /** FT-04 (brief 6e): a duplicate incident ID in the file is skipped. */
    @Test
    public void duplicateIncidentIdIsSkipped() throws Exception {
        List<RescueTeam> teamList = oneTeam();
        String row = "INC-0001,bird,INJURED,Galle Road,1,yes,,0771234567,84,CRITICAL,PENDING_ASSIGNMENT,";
        TestData.writeFile(incidents, TestData.INCIDENT_HEADER, row, row);
        assertEquals(1, files.loadIncidents(teamList).size());
        assertTrue(files.getWarnings().get(0).contains("Duplicate"));
    }

    /** FT-05: an incident that refers to a team that does not exist is skipped. */
    @Test
    public void unknownTeamIdIsSkipped() throws Exception {
        List<RescueTeam> teamList = oneTeam();
        TestData.writeFile(incidents, TestData.INCIDENT_HEADER,
                "INC-0001,bird,INJURED,Galle Road,1,yes,,0771234567,84,CRITICAL,ASSIGNED,T99");
        assertEquals(0, files.loadIncidents(teamList).size());
        assertTrue(files.getWarnings().get(0).contains("T99"));
    }

    /** FT-06: saving and loading again gives the same data (round trip). */
    @Test
    public void saveThenLoadGivesSameData() throws Exception {
        List<RescueTeam> teamList = oneTeam();
        TestData.writeFile(incidents, TestData.INCIDENT_HEADER,
                "INC-0001,bird,INJURED,Galle Road,1,yes,animal carrier,0771234567,84,CRITICAL,ASSIGNED,T10");
        List<RescueIncident> first = files.loadIncidents(teamList);
        files.saveIncidents(first);
        files.saveTeams(teamList);

        List<RescueTeam> teamsAgain = files.loadTeams();
        List<RescueIncident> again = files.loadIncidents(teamsAgain);
        assertEquals(1, again.size());
        assertEquals("Galle Road", again.get(0).getLocation());
        assertEquals("T10", again.get(0).getAssignedTeamId());
        assertEquals(1, teamsAgain.get(0).getCurrentWorkload());
    }

    /** FT-07 (brief 6g): a file that cannot be read gives a FileOperationException. */
    @Test(expected = FileOperationException.class)
    public void unreadableFileGivesFileOperationException() throws Exception {
        incidents.mkdir(); // a folder with the file's name cannot be read as a file
        files.loadIncidents(new ArrayList<RescueTeam>());
    }
}
