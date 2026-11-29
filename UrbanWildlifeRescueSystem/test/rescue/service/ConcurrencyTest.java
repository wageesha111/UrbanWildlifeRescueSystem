package rescue.service;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Before;
import org.junit.Test;

import rescue.TestData;
import rescue.exceptions.TeamUnavailableException;
import rescue.model.RescueIncident;
import rescue.model.RescueTeam;

/** Concurrency tests (brief feature 7): many threads at the same time must not break the data. */
public class ConcurrencyTest {
    private IncidentManager manager;

    @Before
    public void setUp() throws Exception {
        File folder = TestData.tempFolder();
        manager = TestData.managerWithTeams(folder,
                "T10,Ana|Ben,bird|mammal,first aid,animal carrier,AVAILABLE,3,0");
    }

    private String[] validReport(int number) {
        return new String[] {"bird", "injured", "1", "Road " + number, "yes", "", "0771234567"};
    }

    /** CT-01 (brief 7a): 20 reports processed at the same time all get different IDs. */
    @Test
    public void concurrentReportsGetUniqueIds() {
        List<String[]> reports = new ArrayList<String[]>();
        for (int i = 1; i <= 20; i++) {
            reports.add(validReport(i));
        }
        List<String> results = manager.processReportsConcurrently(reports);

        assertEquals(20, results.size());
        assertEquals(20, manager.getIncidents().size());
        Set<String> ids = new HashSet<String>();
        for (RescueIncident incident : manager.getIncidents()) {
            ids.add(incident.getIncidentId());
        }
        assertEquals(20, ids.size()); // no duplicate IDs
    }

    /** CT-02 (brief 7a): invalid reports are rejected in their own thread; valid ones are still added. */
    @Test
    public void invalidReportsDoNotStopValidOnes() {
        List<String[]> reports = new ArrayList<String[]>();
        reports.add(validReport(1));
        reports.add(new String[] {"fish", "injured", "1", "Lake", "no", "", "0771234567"});
        reports.add(validReport(2));
        reports.add(new String[] {"bird", "injured", "1", "", "no", "", "0771234567"});

        List<String> results = manager.processReportsConcurrently(reports);
        assertEquals(4, results.size());
        assertEquals(2, manager.getIncidents().size());
    }

    /** CT-03 (brief 7b): priorities of all incidents are calculated in parallel, one line per incident. */
    @Test
    public void prioritiesCalculatedConcurrently() throws Exception {
        for (int i = 1; i <= 5; i++) {
            manager.reportIncident("bird", "injured", "1", "Road " + i, "yes", "", "0771234567");
        }
        List<String> lines = manager.calculatePrioritiesConcurrently();
        assertEquals(5, lines.size());
        for (RescueIncident incident : manager.getIncidents()) {
            assertEquals(84, incident.getPriorityScore());
        }
    }

    /** CT-04 (brief 7c): team search runs for every pending incident at the same time. */
    @Test
    public void teamSearchForAllPendingIncidents() throws Exception {
        for (int i = 1; i <= 4; i++) {
            manager.reportIncident("bird", "injured", "1", "Road " + i, "yes", "", "0771234567");
        }
        List<String> lines = manager.searchTeamsForPendingConcurrently();
        assertEquals(4, lines.size());
        for (String line : lines) {
            assertEquals(true, line.contains("T10"));
        }
    }

    /** Thread used by CT-05: tries to give one incident to the team. */
    private static class TakeTask implements Runnable {
        private final RescueTeam team;
        private final List<String> results;

        TakeTask(RescueTeam team, List<String> results) {
            this.team = team;
            this.results = results;
        }

        @Override
        public void run() {
            try {
                team.takeIncident();
                results.add("taken");
            } catch (TeamUnavailableException e) {
                results.add("refused");
            }
        }
    }

    /** CT-05: 10 threads try to use a team with space for 3; exactly 3 succeed (synchronized works). */
    @Test
    public void teamWorkloadIsThreadSafe() throws Exception {
        RescueTeam team = manager.findTeam("T10");
        List<String> results = java.util.Collections.synchronizedList(new ArrayList<String>());
        List<Thread> threads = new ArrayList<Thread>();
        for (int i = 0; i < 10; i++) {
            threads.add(new Thread(new TakeTask(team, results)));
        }
        for (Thread thread : threads) {
            thread.start();
        }
        for (Thread thread : threads) {
            thread.join();
        }
        int taken = 0;
        for (String result : results) {
            if (result.equals("taken")) {
                taken++;
            }
        }
        assertEquals(3, taken);
        assertEquals(3, team.getCurrentWorkload());
    }
}
