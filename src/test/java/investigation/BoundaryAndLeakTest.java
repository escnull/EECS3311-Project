package investigation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import investigation.agent.FactChecker;
import investigation.model.Investigator;

/** Boundary and invalid-input tests for the deterministic validators. */
public class BoundaryAndLeakTest {

    @Test
    public void nameLengthBoundaryIsThirty() {
        assertNull(Investigator.validate("A".repeat(30), List.of("Methodical")));
        assertNotNull(Investigator.validate("A".repeat(31), List.of("Methodical")));
    }

    @Test
    public void emptyOrWhitespaceNameIsRejected() {
        assertNotNull(Investigator.validate("", List.of("Methodical")));
        assertNotNull(Investigator.validate("   ", List.of("Methodical")));
        assertNotNull(Investigator.validate(null, List.of("Methodical")));
    }

    @Test
    public void nameWithDigitsOrSymbolsIsRejected() {
        assertNotNull(Investigator.validate("Sam123", List.of("Methodical")));
        assertNotNull(Investigator.validate("Sam;DROP", List.of("Methodical")));
        assertNull(Investigator.validate("Mary-Jane O'Neil Jr.", List.of("Methodical")));
    }

    @Test
    public void attributeCountBoundaryIsOneToTwo() {
        assertNotNull(Investigator.validate("Sam", List.of()));
        assertNull(Investigator.validate("Sam", List.of("Methodical")));
        assertNull(Investigator.validate("Sam", List.of("Methodical", "Charismatic")));
        assertNotNull(Investigator.validate("Sam", List.of("Methodical", "Charismatic", "Perceptive")));
    }

    @Test
    public void unknownAndDuplicateAttributesAreRejected() {
        assertNotNull(Investigator.validate("Sam", List.of("Invisible")));
        assertNotNull(Investigator.validate("Sam", List.of("Methodical", "methodical")));
    }

    @Test
    public void confessionsAreAlwaysTreatedAsLeaks() {
        assertTrue(FactChecker.leaks("Fine. I killed him.", List.of()));
        assertTrue(FactChecker.leaks("I CONFESS, it was me", List.of()));
    }

    @Test
    public void closeCopyOfASecretIsALeakButSmallTalkIsNot() {
        List<String> forbidden = List.of("She bought arsenic and poured it into her uncle's tea to stop him changing the will");
        assertTrue(FactChecker.leaks("She bought arsenic and poured it into the tea to stop the will changing.", forbidden));
        assertFalse(FactChecker.leaks("The weather has been lovely for the roses this week.", forbidden));
        assertFalse(FactChecker.leaks("", forbidden));
    }

    @Test
    public void culpritNamedWithGuiltWordsIsDetected() {
        assertTrue(FactChecker.revealsCulprit("Clara Whitmore is the murderer.", "Clara Whitmore"));
        assertFalse(FactChecker.revealsCulprit("Clara Whitmore sat in the garden.", "Clara Whitmore"));
        assertFalse(FactChecker.revealsCulprit("The murderer is still unknown.", "Clara Whitmore"));
        assertFalse(FactChecker.revealsCulprit("Anything at all", null));
    }
}
