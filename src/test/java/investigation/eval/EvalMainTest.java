package investigation.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import investigation.util.Json;

/** The KUMA protocol needs exactly one compact JSON object per line with the matching id. */
public class EvalMainTest {

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parse(String line) {
        return (Map<String, Object>) Json.parse(line);
    }

    @Test
    public void responseIsOneLineWithIdOutputAndExportFlag() {
        String line = EvalMain.responseLine("7", "You go to Kitchen.");
        assertFalse(line.contains("\n"));
        Map<String, Object> m = parse(line);
        assertEquals("7", m.get("id"));
        assertEquals("You go to Kitchen.", m.get("output"));
        assertEquals(Boolean.FALSE, m.get("telemetry_export_ok"));
    }

    @Test
    public void multiLineOutputAndQuotesSurviveARoundTrip() {
        String output = "Line one\nLine \"two\" with \\ backslash\n\tTabbed\r\n[Changes] Reputation +1";
        String line = EvalMain.responseLine("1", output);
        assertFalse(line.contains("\n"));
        assertFalse(line.contains("\r"));
        assertEquals(output, parse(line).get("output"));
    }

    @Test
    public void controlCharactersAndUnicodeAreHandled() {
        String output = "bell\u0007 café — 日本語";
        String line = EvalMain.responseLine("2", output);
        assertFalse(line.contains("\n"));
        assertEquals(output, parse(line).get("output"));
    }

    @Test
    public void emptyOutputStillProducesValidJson() {
        String line = EvalMain.responseLine("3", "");
        assertTrue(line.startsWith("{"));
        assertEquals("", parse(line).get("output"));
    }
}
