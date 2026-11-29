package rescue.service;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import rescue.TestData;
import rescue.exceptions.InvalidPriorityException;
import rescue.model.Condition;
import rescue.model.PriorityLevel;
import rescue.model.RescueIncident;

/** Unit tests for the priority rules (brief feature 3). */
public class PriorityCalculatorTest {
    private final PriorityCalculator calculator = new PriorityCalculator();

    /** UT-08: injured (30) + danger (30) + 1 animal (4) + road (20) = 84 -> CRITICAL. */
    @Test
    public void injuredBirdOnRoadIsCritical() throws Exception {
        RescueIncident incident = TestData.incident("INC-T1", "bird", Condition.INJURED, 1, "Galle Road",
                true, TestData.equipment());
        calculator.assignPriority(incident);
        assertEquals(84, incident.getPriorityScore());
        assertEquals(PriorityLevel.CRITICAL, incident.getPriorityLevel());
    }

    /** UT-09: abandoned (10) + no danger (0) + 1 animal (4) + park (5) = 19 -> LOW. */
    @Test
    public void abandonedAnimalInParkIsLow() throws Exception {
        RescueIncident incident = TestData.incident("INC-T2", "mammal", Condition.ABANDONED, 1, "City park",
                false, TestData.equipment());
        calculator.assignPriority(incident);
        assertEquals(19, incident.getPriorityScore());
        assertEquals(PriorityLevel.LOW, incident.getPriorityLevel());
    }

    /** UT-10: the number of animals gives at most 20 points, even for 10 animals. */
    @Test
    public void animalCountPointsAreCapped() throws Exception {
        // trapped (25) + no danger (0) + 10 animals (max 20) + other place (10) = 55
        RescueIncident incident = TestData.incident("INC-T3", "reptile", Condition.TRAPPED, 10, "Kandy",
                false, TestData.equipment());
        assertEquals(55, calculator.calculateScore(incident));
    }

    /** UT-11: the level boundaries 70 / 50 / 30 give the right level. */
    @Test
    public void levelBoundaries() throws Exception {
        assertEquals(PriorityLevel.CRITICAL, calculator.getLevel(70));
        assertEquals(PriorityLevel.HIGH, calculator.getLevel(69));
        assertEquals(PriorityLevel.HIGH, calculator.getLevel(50));
        assertEquals(PriorityLevel.MEDIUM, calculator.getLevel(49));
        assertEquals(PriorityLevel.MEDIUM, calculator.getLevel(30));
        assertEquals(PriorityLevel.LOW, calculator.getLevel(29));
    }

    /** UT-12 (brief 6b): a score above 100 is an invalid priority. */
    @Test(expected = InvalidPriorityException.class)
    public void scoreAbove100IsInvalid() throws Exception {
        calculator.getLevel(101);
    }

    /** UT-13 (brief 6b): a negative score is an invalid priority. */
    @Test(expected = InvalidPriorityException.class)
    public void negativeScoreIsInvalid() throws Exception {
        calculator.getLevel(-1);
    }
}
