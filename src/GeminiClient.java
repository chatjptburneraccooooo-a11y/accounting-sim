import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.*;
import java.util.Properties;
import java.util.regex.*;
public final class GeminiClient {
    public static final int PER_REQUEST = 9;          // questions asked for in one request
    private static final ZoneId GOOGLE = ZoneId.of("America/Los_Angeles");  // quota resets at its midnight
    private static final Path COUNT = Path.of(System.getProperty("java.io.tmpdir"), "accsim_calls.txt");
    private final int dailyLimit;
    private final String apiKey;                      // never printed or sent to the browser
    private final String model;
    public GeminiClient() {
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(Path.of("config.properties"))) {
            p.load(r);
        } catch (IOException e) {
            System.out.println("No config.properties - reading GEMINI_API_KEY from the environment.");
        }
        apiKey = setting(p, "GEMINI_API_KEY", "");
        model = setting(p, "GEMINI_MODEL", "gemini-3.5-flash-lite");
        dailyLimit = Integer.parseInt(setting(p, "GEMINI_DAILY_LIMIT", "500"));
    }
    // an environment variable (Vercel) wins over config.properties (your computer)
    private static String setting(Properties p, String name, String fallback) {
        return System.getenv().getOrDefault(name, p.getProperty(name, fallback)).trim();
    }
    public int requestsLeft() {
        return apiKey.isEmpty() ? 0 : Math.max(0, dailyLimit - used());
    }
    public long restockMillis() {   // next midnight Pacific time
        return LocalDate.now(GOOGLE).plusDays(1).atStartOfDay(GOOGLE).toInstant().toEpochMilli();
    }
    // used to lock answers; every server copy with the same API key gets the same result
    public byte[] secretBytes() {
        try {
            return MessageDigest.getInstance("SHA-256")
                .digest(("answers:" + apiKey).getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public synchronized String generate(int chapter, String topic) throws IOException {
        if (apiKey.isEmpty()) throw new IOException("GEMINI_API_KEY is not set.");
        if (requestsLeft() == 0) throw new IOException("Daily limit reached.");
        record(used() + 1);
        String ask = "Write " + PER_REQUEST + " new and varied introductory financial accounting questions (IFRS, Canada) on " + topic
          + ", three each at levels 1, 2 and 3, mixing multiple choice, journal entries and calculations."
          + " Output one question per line, no markdown. Format: type|" + chapter
          + "|level|question|answer|solution steps separated by ~ . type C: answer is optA;optB;optC;optD=a (letter a-d)."
          + " type J: answer is D:Account:1000;C:Account:1000. type S: answer is Label:1000;Label:2000."
          + " Put all needed figures in the question. Plain numbers without commas or $ in answers."
          + " Never use | inside a field. Check the arithmetic. Variation number " + System.nanoTime() % 10000;
        String body = "{\"contents\":[{\"parts\":[{\"text\":" + Question.quote(ask) + "}]}]}";
        HttpRequest req = HttpRequest.newBuilder(URI.create(
                "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent"))
            .header("x-goog-api-key", apiKey)     // header, so the key is not in the URL
            .header("Content-Type", "application/json")
            .timeout(Duration.ofSeconds(40))
            .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        try {
            HttpResponse<String> res = HttpClient.newHttpClient().send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) {
                System.out.println("Gemini error " + res.statusCode() + ": " + res.body());
                // stop asking until restock only when the DAILY quota is used up
                if (res.statusCode() == 429 && res.body().contains("PerDay")) record(dailyLimit);
                throw new IOException("Gemini error " + res.statusCode());
            }
            Matcher m = Pattern.compile("\"text\"\\s*:\\s*\"((?:[^\"\\\\]++|\\\\.)*+)\"").matcher(res.body());
            StringBuilder text = new StringBuilder();
            while (m.find()) text.append(unescape(m.group(1)));
            return text.toString();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Request interrupted.");
        }
    }

    // turns JSON codes such as \n and \u0027 back into normal characters
    private static String unescape(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\') {
                c = s.charAt(++i);
                if (c == 'n') c = '\n';
                else if (c == 't' || c == 'r') c = ' ';
                else if (c == 'u') {
                    c = (char) Integer.parseInt(s.substring(i + 1, i + 5), 16);
                    i += 4;
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    private int used() {
        try {
            String[] x = Files.readString(COUNT).trim().split(" ");
            return x[0].equals(LocalDate.now(GOOGLE).toString()) ? Integer.parseInt(x[1]) : 0;
        } catch (IOException | RuntimeException e) {
            return 0;   // no count saved yet
        }
    }
    private void record(int count) throws IOException {
        Files.writeString(COUNT, LocalDate.now(GOOGLE) + " " + count);
    }
}

