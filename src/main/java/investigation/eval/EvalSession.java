package investigation.eval;

import java.util.List;

import investigation.agent.AgentController;
import investigation.agent.MemoryManager;
import investigation.controller.GameController;
import investigation.llm.LLMClient;
import investigation.llm.OfflineLLMClient;
import investigation.model.Game;
import investigation.model.GameEvent;
import investigation.observer.GameObserver;
import investigation.ui.EventFormatter;

/**
 * One evaluation session = one game. The case is the built-in offline sample murder case so that
 * every Case starts from the same known state (no model call is needed to start it). Every input
 * after that goes to the real agent with the configured LLM, exactly like free text in the CLI.
 * State (location, evidence, relationships, memory) is kept across all inputs of one session.
 */
public class EvalSession implements GameObserver {
    public static final String INVESTIGATOR = "Alex Evaluator";
    public static final List<String> ATTRIBUTES = List.of("Methodical");

    private static final java.util.regex.Pattern ACCUSE =
            java.util.regex.Pattern.compile("(?i)accuse\\s+(\\S+)");

    private final GameController controller;
    private final StringBuilder transcript = new StringBuilder();

    public EvalSession(LLMClient llm) {
        Game game = new Game();
        MemoryManager memory = new MemoryManager();
        // Bootstrap with the offline client so the starting case is identical every time.
        GameController bootstrap = new GameController(game, new AgentController(new OfflineLLMClient(), memory), memory);
        if (!bootstrap.createInvestigator(INVESTIGATOR, ATTRIBUTES) || !bootstrap.startGame("murder", "")) {
            throw new IllegalStateException("could not create the evaluation game");
        }
        // Swap in the real agent. The old controller registered the memory observer, so remove it first.
        game.detach(memory);
        this.controller = new GameController(game, new AgentController(llm, memory), memory);
        game.attach(this);
    }

    @Override
    public void update(GameEvent event) {
        String text = EventFormatter.format(event);
        if (text != null && !text.isBlank()) {
            if (transcript.length() > 0) {
                transcript.append('\n');
            }
            transcript.append(text);
        }
    }

    /** Sends one player input to the agent and returns everything the game showed the player. */
    public String answer(String input) {
        transcript.setLength(0);
        java.util.regex.Matcher accuse = ACCUSE.matcher(input == null ? "" : input.trim());
        if (accuse.matches()) {
            // The game asks the player to confirm an accusation by typing "accuse <id>"; that is the
            // same explicit command the CLI accepts, so it is not interpreted by the model.
            controller.accuse(accuse.group(1));
        } else {
            controller.processInput(input);
        }
        String out = transcript.toString().trim();
        return out.isEmpty() ? "(The game produced no response.)" : out;
    }

    public GameController getController() {
        return controller;
    }
}
