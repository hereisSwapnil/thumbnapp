import app.hereisswapnil.thumbnapp.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

/** Compare actual debug Kotlin classes against an independent renderer of the web word arrays. */
class WebReplay {
    static String render(JSONArray words, boolean hasPrevious) {
        var text = new StringBuilder();
        for (Object value : words) {
            JSONObject word = (JSONObject) value;
            if (hasPrevious && !word.optBoolean("join")) text.append(' ');
            text.append(word.getString("text"));
            hasPrevious = true;
        }
        return text.toString();
    }

    public static void main(String[] args) throws Exception {
        var traces = new JSONArray(new String(System.in.readAllBytes(), StandardCharsets.UTF_8));
        int count = 0;
        for (Object value : traces) {
            var trace = (JSONObject) value;
            var batches = trace.getJSONArray("batches");
            var reducer = new WebTranscript();
            String draft = "", frozen = "", open = "", tail = "";
            for (int i = 0; i < batches.length(); i++) {
                var events = batches.getJSONArray(i);
                boolean finish = i + 1 == batches.length();
                for (Object item : events) {
                    var event = (JSONObject) item;
                    switch (event.getString("type")) {
                        case "commit" -> {
                            frozen += render(event.getJSONArray("words"), !frozen.isEmpty());
                            open = tail = "";
                        }
                        case "partial" -> {
                            open = render(event.getJSONArray("open"), false);
                            tail = render(event.getJSONArray("tail"), !open.isEmpty());
                        }
                        case "eou" -> { }
                        default -> throw new AssertionError("Unexpected event in short English clip");
                    }
                }
                if (finish) open = tail = "";
                var result = reducer.consume(new SpeechBatch(TinyAsrKt.speechEvents(events), finish));
                draft += DictationKt.confirmedText(draft, "", result.getCommits(), draft.isEmpty(), finish);
                if (!draft.equals(frozen) || !open.equals(result.getOpen()) || !tail.equals(result.getTail())
                        || result.getFinal() != finish || result.getReplacement() != null) {
                    throw new AssertionError(trace.getString("clip") + " beam " + trace.getInt("beam") + " batch " + i);
                }
                count++;
            }
            if (draft.isBlank()) throw new AssertionError("No committed speech for " + trace.getString("clip"));
        }
        System.out.printf("Matched %d traces and %d batches.%n", traces.length(), count);
    }
}
