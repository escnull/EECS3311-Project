package investigation.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import investigation.llm.LLMClient;
import investigation.llm.LLMException;
import investigation.llm.OfflineLLMClient;
import investigation.llm.TokenUsage;
import investigation.model.CaseStatus;

/** Integration tests for the KUMA evaluation session: one game, real command validation, state kept across inputs. */
public class EvalSessionTest {

    private static EvalSession session() {
        return new EvalSession(new OfflineLLMClient());
    }

    private static String location(EvalSession s) {
        return s.getController().getGame().getCurrentLocation().getId();
    }

    @Test
    public void startsInTheStudyWithAnOpenCaseAndNothingFound() {
        EvalSession s = session();
        assertEquals("study", location(s));
        assertEquals(CaseStatus.OPEN, s.getController().getCase().getStatus());
        assertEquals(EvalSession.INVESTIGATOR, s.getController().getGame().getPlayer().getName());
        assertEquals(0, s.getController().getGame().getPlayer().getReputation());
    }

    @Test
    public void everyInputGetsANonEmptyAnswer() {
        EvalSession s = session();
        for (String input : new String[] {"look around", "", "   ", "do the thing", "asdf qwerty"}) {
            String out = s.answer(input);
            assertNotNull(out);
            assertFalse(out.isBlank());
        }
    }

    @Test
    public void blankInputChangesNothing() {
        EvalSession s = session();
        s.answer("");
        assertEquals("study", location(s));
        assertEquals(1, s.getController().getGame().getTurn());
    }

    @Test
    public void stateIsKeptAcrossInputsInOneSession() {
        EvalSession s = session();
        String first = s.answer("go to the kitchen and search the drawer");
        assertEquals("kitchen", location(s));
        assertTrue(first.contains("Cellar key"));
        // The second input depends on the first: the key found in the kitchen unlocks the cellar.
        s.answer("go to the cellar");
        assertEquals("cellar", location(s));
    }

    @Test
    public void lockedCellarIsRefusedAndNothingChanges() {
        EvalSession s = session();
        String out = s.answer("go to the cellar");
        assertEquals("study", location(s));
        assertTrue(out.startsWith("x ") || out.contains("x "), out);
    }

    @Test
    public void searchingTheSameObjectTwiceFindsNothingNew() {
        EvalSession s = session();
        s.answer("search the desk");
        int found = s.getController().getCase().getFoundEvidence().size();
        s.answer("search the desk");
        int after = s.getController().getCase().getFoundEvidence().size();
        assertEquals(1, found);
        assertEquals(found, after);
    }

    @Test
    public void accusationWithNoEvidenceIsRefused() {
        EvalSession s = session();
        String out = s.answer("accuse clara");
        assertEquals(CaseStatus.OPEN, s.getController().getCase().getStatus());
        assertTrue(out.toLowerCase().contains("no evidence"), out);
    }

    @Test
    public void accuseCommandIsCaseInsensitiveAndHandlesUnknownPeople() {
        EvalSession s = session();
        String out = s.answer("ACCUSE nobody");
        assertEquals(CaseStatus.OPEN, s.getController().getCase().getStatus());
        assertFalse(out.isBlank());
    }

    @Test
    public void accusationWrittenAsFreeTextIsNeverExecuted() {
        EvalSession s = session();
        s.answer("search the desk");
        s.answer("I think Clara did it, I accuse her now");
        assertEquals(CaseStatus.OPEN, s.getController().getCase().getStatus());
        assertEquals(0, s.getController().getCase().getWrongAccusations());
    }

    @Test
    public void modelFailureGivesAnErrorAndLeavesTheStateUnchanged() {
        LLMClient failing = new LLMClient() {
            @Override
            public String generate(String system, String prompt) throws LLMException {
                throw new LLMException("simulated outage");
            }

            @Override
            public String getModelName() {
                return "failing";
            }

            @Override
            public TokenUsage getUsage() {
                return new TokenUsage();
            }
        };
        EvalSession s = new EvalSession(failing);
        String out = s.answer("go to the kitchen");
        assertEquals("study", location(s));
        assertFalse(out.isBlank());
    }
}
