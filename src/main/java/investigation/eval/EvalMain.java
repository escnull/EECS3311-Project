package investigation.eval;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import investigation.config.AppConfig;
import investigation.llm.LLMClient;
import investigation.llm.LLMClientFactory;
import investigation.util.Json;

/**
 * KUMA evaluation entry point: java -jar my-agent.jar --eval-session
 * Reads one JSON object per line from stdin ({"id","input","otlp"}), runs the input through the
 * real agent in one persistent session, and writes one JSON line per input to stdout
 * ({"id","output","telemetry_export_ok"}). stdout carries JSON only; diagnostics go to stderr.
 * Trace export is not implemented (the game uses its own HTTP client), so telemetry_export_ok is false.
 */
public final class EvalMain {
    private EvalMain() { }

    /** One compact JSON object on a single line (Json.write pretty-prints, which the protocol forbids). */
    public static String responseLine(String id, String output) {
        return "{\"id\":" + Json.write(id) + ",\"output\":" + Json.write(output)
                + ",\"telemetry_export_ok\":false}";
    }

    @SuppressWarnings("unchecked")
    public static void run() {
        PrintStream jsonOut = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        System.setOut(System.err); // nothing but JSON may reach the real stdout
        try {
            LLMClient llm = LLMClientFactory.create(AppConfig.load());
            System.err.println("Evaluation session using " + llm.getModelName());
            EvalSession session = new EvalSession(llm);
            BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
            String line;
            while ((line = in.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                Map<String, Object> request = (Map<String, Object>) Json.parse(line);
                String id = String.valueOf(request.get("id"));
                String input = String.valueOf(request.get("input"));
                String answer = session.answer(input);
                jsonOut.println(responseLine(id, answer));
                if (jsonOut.checkError()) {
                    throw new IllegalStateException("Response pipe closed");
                }
            }
        } catch (Exception e) {
            System.err.println("Evaluation failed: " + e);
            System.exit(1);
        }
    }
}
