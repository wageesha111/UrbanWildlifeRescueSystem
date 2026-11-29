package rescue.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import java.io.File;

import org.junit.Before;
import org.junit.Test;

import rescue.TestData;
import rescue.exceptions.InvalidStatusException;
import rescue.exceptions.MissingEquipmentException;
import rescue.exceptions.MissingLocationException;
import rescue.exceptions.TeamUnavailableException;
import rescue.io.FileManager;
import rescue.model.IncidentStatus;
import rescue.model.RescueIncident;
import rescue.model.RescueTeam;
import rescue.model.TeamStatus;

/** Integration tests: report -> assign -> update status, with real (temporary) CSV files. */
public class IncidentManagerTest {
    private File folder;
    private IncidentManager manager;

    @Before
    public void setUp() throws Exception {
        folder = TestData.tempFolder();
        manager = TestData.managerWithTeams(folder,
                "T10,Ana|Ben,mammal,first aid,animal carrier,AVAILABLE,1,0",
                "T11,Cara|Dan,mammal,first aid,animal carrier,UNAVAILABLE,2,0",
                "T12,Eve|Fin,mammal,first aid,net,AVAILABLE,2,0");
    }

    private RescueIncident reportInjuredMammal() throws Exception {
        return manager.reportIncident("mammal", "injured", "1", "Kandy", "no", "animal carrier", "0771234567");
    }

    /** IT-01: a new report gets a unique ID, a priority and the status PENDING_ASSIGNMENT. */
    @Test
    public void reportIncidentCreatesPendingIncident() throws Exception {
        RescueIncident first = reportInjuredMammal();
        RescueIncident second = reportInjuredMammal();
        assertEquals("INC-0001", first.getIncidentId());
        assertEquals("INC-0002", second.getIncidentId());
        assertEquals(IncidentStatus.PENDING_ASSIGNMENT, first.getStatus());
        assertEquals(44, first.getPriorityScore()); // 30 + 0 + 4 + 10
    }

    /** IT-02 (brief 6c): a report without a location is rejected and nothing is added. */
    @Test(expected = MissingLocationException.class)
    public void reportWithoutLocationIsRejected() throws Exception {
        manager.reportIncident("mammal", "injured", "1", "", "no", "", "0771234567");
    }

    /** IT-03: assigning a suitable team links the team, sets ASSIGNED and adds to the workload. */
    @Test
    public void assignTeamLinksTeamAndIncident() throws Exception {
        RescueIncident incident = reportInjuredMammal();
        manager.assignTeam(incident.getIncidentId(), "T10");
        RescueTeam team = manager.findTeam("T10");
        assertEquals(IncidentStatus.ASSIGNED, incident.getStatus());
        assertSame(team, incident.getAssignedTeam()); // the association is an object reference
        assertEquals(1, team.getCurrentWorkload());
    }

    /** IT-04 (brief 6h): assigning an unavailable team is refused. */
    @Test(expected = TeamUnavailableException.class)
    public void assignUnavailableTeamIsRefused() throws Exception {
        RescueIncident incident = reportInjuredMammal();
        manager.assignTeam(incident.getIncidentId(), "T11");
    }

    /** IT-05 (brief 6i): assigning a team without the required equipment is refused. */
    @Test(expected = MissingEquipmentException.class)
    public void assignTeamWithoutEquipmentIsRefused() throws Exception {
        RescueIncident incident = reportInjuredMammal();
        manager.assignTeam(incident.getIncidentId(), "T12");
    }

    /** IT-06: ASSIGNED -> IN_PROGRESS -> COMPLETED works and the team becomes free again. */
    @Test
    public void statusFlowFreesTheTeam() throws Exception {
        RescueIncident incident = reportInjuredMammal();
        manager.assignTeam(incident.getIncidentId(), "T10");
        manager.updateStatus(incident.getIncidentId(), IncidentStatus.IN_PROGRESS);
        manager.updateStatus(incident.getIncidentId(), IncidentStatus.COMPLETED);
        RescueTeam team = manager.findTeam("T10");
        assertEquals(IncidentStatus.COMPLETED, incident.getStatus());
        assertEquals(0, team.getCurrentWorkload());
        assertEquals(TeamStatus.AVAILABLE, team.getStatus());
    }

    /** IT-07: skipping a step (ASSIGNED -> COMPLETED) is not allowed. */
    @Test(expected = InvalidStatusException.class)
    public void skippingAStatusIsRefused() throws Exception {
        RescueIncident incident = reportInjuredMammal();
        manager.assignTeam(incident.getIncidentId(), "T10");
        manager.updateStatus(incident.getIncidentId(), IncidentStatus.COMPLETED);
    }

    /** IT-08: a status typed by the user that does not exist is rejected. */
    @Test(expected = InvalidStatusException.class)
    public void unknownStatusTextIsRejected() throws Exception {
        IncidentStatus.fromString("DONE");
    }

    /** IT-09: data is saved, so a new manager that reads the same files sees the same incident and team link. */
    @Test
    public void dataIsSavedAndLoadedAgain() throws Exception {
        RescueIncident incident = reportInjuredMammal();
        manager.assignTeam(incident.getIncidentId(), "T10");

        FileManager files = new FileManager(new File(folder, "incidents.csv").getPath(),
                new File(folder, "teams.csv").getPath(), new File(folder, "report.txt").getPath());
        IncidentManager reloaded = new IncidentManager(files);
        reloaded.loadData();
        RescueIncident loaded = reloaded.findIncident(incident.getIncidentId());
        assertEquals(IncidentStatus.ASSIGNED, loaded.getStatus());
        assertSame(reloaded.findTeam("T10"), loaded.getAssignedTeam());
        assertEquals(1, reloaded.findTeam("T10").getCurrentWorkload());
    }
}
