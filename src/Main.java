import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Executors;
public class Main {
    private static final String[] TOPICS = {"Introduction and financial statements", "Accounting information systems",
        "Accrual accounting", "Financial statement analysis", "Cash and equity investments",
        "Revenue recognition and receivables", "Inventory", "Property, plant, equipment and intangibles",
        "Liabilities", "Shareholders equity", "Statement of cash flows"};
    private static final GeminiClient gemini = new GeminiClient();
    private static final QuestionBank bank = new QuestionBank(gemini);
    public static void main(String[] args) throws IOException {
        // default 127.0.0.1 = only your own computer can connect (Docker sets HOST)
        String host = System.getenv().getOrDefault("HOST", "127.0.0.1");
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.createContext("/", Main::handle);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("Open http://localhost:8080");
    }
    private static void handle(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        try {
            String q = ex.getRequestURI().getRawQuery();
            String[] v = q == null ? new String[0] : q.split("&");
            for (int i = 0; i < v.length; i++)
                v[i] = URLDecoder.decode(v[i].substring(v[i].indexOf('=') + 1), StandardCharsets.UTF_8);
            if (path.equals("/api/questions")) {      // ?ch=5&seen=a,b,c
                int c = Integer.parseInt(v[0]);
                Set<String> seen = new HashSet<>(Arrays.asList(v[1].split(",")));
                send(ex, "application/json", bank.roundJson(c, TOPICS[c - 1], seen));
            } else if (path.equals("/api/status")) {   // ?seen=a,b,c
                Set<String> seen = new HashSet<>(Arrays.asList(v[0].split(",")));
                int left = bank.unseen(seen) + gemini.requestsLeft() * GeminiClient.PER_REQUEST;
                long restock = gemini.restockMillis();
                send(ex, "application/json", "{\"left\":" + left + ",\"restock\":" + restock + "}");
            } else if (path.equals("/api/check")) {
                Question item = bank.unlock(v[0]);
                int score = item.score(v[1]);
                send(ex, "application/json", "{\"score\":" + score + ",\"steps\":"
                    + Question.quote(score == 100 ? "" : item.getSteps()) + "}");
            } else if (path.equals("/")) {
                file(ex, "index.html", "text/html");
            } else if (path.equals("/style.css")) {
                file(ex, "style.css", "text/css");
            } else if (path.equals("/logo.svg")) { file(ex, "logo.svg", "image/svg+xml"); } else if (path.equals("/app.js")) {
                file(ex, "app.js", "text/javascript");
            } else {
                ex.sendResponseHeaders(404, -1);
            }
        } catch (RuntimeException | IOException | java.security.GeneralSecurityException e) {
            ex.sendResponseHeaders(400, -1);
        } finally {
            ex.close();
        }
    }
    // only the names listed above can be read, so config.properties is never served
    private static void file(HttpExchange ex, String name, String type) throws IOException {
        Path p = Path.of("web", name);
        if (!Files.exists(p)) { ex.sendResponseHeaders(404, -1); return; }
        reply(ex, type, Files.readAllBytes(p));
    }
    private static void send(HttpExchange ex, String type, String s) throws IOException {
        reply(ex, type, s.getBytes(StandardCharsets.UTF_8));
    }
    private static void reply(HttpExchange ex, String type, byte[] data) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        ex.sendResponseHeaders(200, data.length);
        try (OutputStream out = ex.getResponseBody()) { out.write(data); }
    }
}

