import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.crypto.Cipher;
import javax.crypto.spec.*;

// Saved questions come from questions.txt. New Gemini questions are added to it.
public class QuestionBank {
    private static final Path FILE = Path.of("questions.txt");
    private final GeminiClient gemini;
    private final SecretKeySpec lockKey;
    private final List<String> lines = new CopyOnWriteArrayList<>();
    private final Set<String> prompts = new HashSet<>();  // blocks duplicate questions

    public QuestionBank(GeminiClient gemini) {
        this.gemini = gemini;
        this.lockKey = new SecretKeySpec(gemini.secretBytes(), "AES");
        try {
            for (String line : Files.readAllLines(FILE, StandardCharsets.UTF_8)) add(line);
        } catch (IOException e) {
            System.out.println("Could not read questions.txt");
        }
    }

    // line format: type|chapter|level|prompt|answer|steps
    public static Question parse(String line) {
        String[] p = line.trim().split("\\|");
        if (p.length != 6) throw new IllegalArgumentException("Wrong number of fields");
        int c = Integer.parseInt(p[1]), l = Integer.parseInt(p[2]);
        if (p[0].equals("C")) return new ChoiceQuestion(c, l, p[3], p[4], p[5]);
        if (p[0].equals("J")) return new JournalQuestion(c, l, p[3], p[4], p[5]);
        if (p[0].equals("S")) return new StatementQuestion(c, l, p[3], p[4], p[5]);
        throw new IllegalArgumentException("Unknown type");
    }

    private synchronized boolean add(String line) {
        try {
            parse(line);
            if (!prompts.add(line.trim().split("\\|")[3].toLowerCase())) return false;
            lines.add(line.trim());
            return true;
        } catch (RuntimeException bad) {
            return false;   // skip badly formatted lines
        }
    }

    private static String id(String line) { return Integer.toHexString(line.hashCode()); }

    // how many saved questions this player has not seen yet
    public int unseen(Set<String> seen) {
        int n = 0;
        for (String line : lines) if (!seen.contains(id(line))) n++;
        return n;
    }

    private List<String> chapterLines(int chapter) {
        List<String> found = new ArrayList<>();
        for (String line : lines) if (parse(line).getChapter() == chapter) found.add(line);
        Collections.shuffle(found);
        return found;
    }

    // picks 3 questions: unseen first, then ask Gemini, then quietly reuse old ones
    public String roundJson(int chapter, String topic, Set<String> seen) throws GeneralSecurityException {
        List<String> pool = chapterLines(chapter);
        long fresh = pool.stream().filter(s -> !seen.contains(id(s))).count();
        if (fresh < 3 && gemini.requestsLeft() > 0) {
            try {
                for (String line : gemini.generate(chapter, topic).split("\n"))
                    if (add(line) && parse(line.trim()).getChapter() == chapter) save(line.trim());
                pool = chapterLines(chapter);
            } catch (IOException e) {
                System.out.println("Using saved questions: " + e.getMessage());
            }
        }
        pool.sort(Comparator.comparing((String s) -> seen.contains(id(s))));  // unseen go first
        List<String> picked = new ArrayList<>();
        for (boolean old : new boolean[] {false, true})
            for (int level = 1; level <= 3; level++)
                for (String s : pool)
                    if (picked.size() < 3 && !picked.contains(s) && seen.contains(id(s)) == old
                            && parse(s).getLevel() == level) { picked.add(s); break; }
        for (String s : pool) if (picked.size() < 3 && !picked.contains(s)) picked.add(s);
        picked.sort(Comparator.comparingInt((String s) -> parse(s).getLevel()));
        StringJoiner json = new StringJoiner(",", "[", "]");
        for (String s : picked)
            json.add(parse(s).toJson(lock(s)).replaceFirst("\\{", "{\"id\":\"" + id(s) + "\","));
        return json.toString();
    }

    private synchronized void save(String line) {
        try {
            Files.writeString(FILE, System.lineSeparator() + line, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.out.println("Could not save to questions.txt; keeping it in memory.");
        }
    }

    private String lock(String text) throws GeneralSecurityException {
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, lockKey, new GCMParameterSpec(128, iv));
        byte[] data = c.doFinal(text.getBytes(StandardCharsets.UTF_8));
        byte[] all = Arrays.copyOf(iv, 12 + data.length);
        System.arraycopy(data, 0, all, 12, data.length);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(all);
    }

    public Question unlock(String token) throws GeneralSecurityException {
        byte[] all = Base64.getUrlDecoder().decode(token);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, lockKey, new GCMParameterSpec(128, all, 0, 12));
        return parse(new String(c.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8));
    }
}

