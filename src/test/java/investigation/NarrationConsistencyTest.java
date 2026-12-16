package investigation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import investigation.agent.AgentController;
import investigation.agent.FactChecker;
import investigation.agent.MemoryManager;
import investigation.command.CommandOutcome;
import investigation.controller.GameController;
import investigation.model.Game;

/**
 * Defects found by KUMA Cases 04, 06 and 07: narration put people in rooms they were not in.
 * Also checks the multi-step prompt rules added after Cases 02, 08 and 10.
 */
public class NarrationConsistencyTest {

    private GameController withScriptedAgent(ScriptedLLM llm) {
        GameController base = TestGames.offlineMurder();
        Game game = base.getGame();
        MemoryManager memory = new MemoryManager();
        return new GameController(game, new AgentController(llm, memory), memory);
    }

    private static CommandOutcome outcome(String summary) {
        return new CommandOutcome("x").major(summary).change("Reputation +1");
    }

    @Test
    public void narrationNamingSomeoneWhoIsNotPresentFallsBackToPlainText() {
        // The player is in the Study with Edmund; Martha is in the Kitchen.
        ScriptedLLM llm = new ScriptedLLM("You find a key while Martha Cole smiles from the stove.");
        GameController c = withScriptedAgent(llm);
        String text = c.getAgentController().generateConsequence(c.getGame(), outcome("found a clue"));
        assertTrue(text.startsWith("Consequence:"), text);
        assertEquals(2, llm.prompts.size(), "one retry before the fallback");
    }

    @Test
    public void narrationNamingOnlyPresentPeopleIsAccepted() {
        ScriptedLLM llm = new ScriptedLLM("Edmund Price watches you in silence.");
        GameController c = withScriptedAgent(llm);
        String text = c.getAgentController().generateConsequence(c.getGame(), outcome("found a clue"));
        assertEquals("Edmund Price watches you in silence.", text);
    }

    @Test
    public void badNarrationIsRetriedAndTheSecondReplyIsUsed() {
        ScriptedLLM llm = new ScriptedLLM("Clara Whitmore gasps from the garden.", "The room falls quiet.");
        GameController c = withScriptedAgent(llm);
        String text = c.getAgentController().generateConsequence(c.getGame(), outcome("found a clue"));
        assertEquals("The room falls quiet.", text);
        assertEquals(2, llm.prompts.size());
    }

    @Test
    public void aPersonNamedInTheDecisionMayBeMentionedEvenIfAbsent() {
        ScriptedLLM llm = new ScriptedLLM("Clara Whitmore storms out when you accuse her.");
        GameController c = withScriptedAgent(llm);
        String text = c.getAgentController().generateConsequence(c.getGame(), outcome("accused Clara Whitmore"));
        assertEquals("Clara Whitmore storms out when you accuse her.", text);
    }

    @Test
    public void consequencePromptListsWhoIsPresent() {
        ScriptedLLM llm = new ScriptedLLM("The room falls quiet.");
        GameController c = withScriptedAgent(llm);
        c.getAgentController().generateConsequence(c.getGame(), outcome("found a clue"));
        assertTrue(llm.prompts.get(0).contains("PEOPLE PRESENT IN THE CURRENT LOCATION: Edmund Price"));
    }

    @Test
    public void arrivalDescriptionNamingAnAbsentPersonFallsBackToTheStoredDescription() {
        ScriptedLLM llm = new ScriptedLLM("Clara Whitmore is waiting for you in the study.");
        GameController c = withScriptedAgent(llm);
        investigation.model.Location study = c.getGame().getCurrentLocation();
        assertEquals(study.getDescription(), c.getAgentController().describeArrival(c.getGame(), study));
    }

    @Test
    public void absentPeopleMentionedChecksFullNamesSurnamesAndWordBoundaries() {
        List<String> absent = List.of("Clara Whitmore", "Felix Hale", "Lady Rose Ashworth");
        assertEquals(List.of("Clara Whitmore"), FactChecker.absentPeopleMentioned("Miss Clara looks up.", absent));
        assertEquals(List.of("Clara Whitmore"), FactChecker.absentPeopleMentioned("Whitmore's niece waits.", absent));
        assertTrue(FactChecker.absentPeopleMentioned("You exhale slowly.", absent).isEmpty(), "Hale inside exhale");
        assertTrue(FactChecker.absentPeopleMentioned("Lady luck is on your side.", absent).isEmpty(), "title only");
        assertFalse(FactChecker.absentPeopleMentioned("Rose Ashworth nods.", absent).isEmpty());
        assertTrue(FactChecker.absentPeopleMentioned("", absent).isEmpty());
        assertTrue(FactChecker.absentPeopleMentioned(null, absent).isEmpty());
    }

    @Test
    public void interpretPromptTellsTheModelToKeepEveryStepAndAllowDestinationObjects() {
        ScriptedLLM llm = new ScriptedLLM("{\"reasoning\":\"x\",\"steps\":[{\"action\":\"move\",\"target\":\"Kitchen\"},"
                + "{\"action\":\"search\",\"target\":\"drawer\"}],\"clarification\":null}");
        GameController c = withScriptedAgent(llm);
        var d = c.getAgentController().interpretAction("go to the kitchen and search the drawer", c.getGame());
        assertEquals(2, d.getCommands().size());
        String prompt = llm.prompts.get(0);
        assertTrue(prompt.contains("Never drop a later action"));
        assertTrue(prompt.contains("NEW location"));
        assertTrue(prompt.contains("SEARCHABLE HERE: desk, fireplace"));
    }
}
