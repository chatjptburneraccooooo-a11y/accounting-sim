
public abstract class Question {
    private final int chapter, level;
    private final String prompt, steps;
    protected final String answer;
    public Question(int chapter, int level, String prompt, String answer, String steps) {
        this.chapter = chapter; this.level = level; this.prompt = prompt;
        this.answer = answer; this.steps = steps;
    }
    public int getChapter() { return chapter; }
    public int getLevel() { return level; }
    public String getSteps() { return steps; }
    public abstract String type();
    public abstract String[] options();      // shown on screen (never the answer)
    public abstract int score(String reply); // 0 to 100
    public String toJson(String token) {
        StringBuilder o = new StringBuilder();
        for (String s : options()) o.append(o.length() > 0 ? "," : "").append(quote(s));
        return "{\"token\":" + quote(token) + ",\"level\":" + level + ",\"type\":\"" + type()
             + "\",\"prompt\":" + quote(prompt) + ",\"options\":[" + o + "]}";
    }
    public static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replaceAll("\\s", " ") + "\"";
    }
    protected static boolean same(String a, String b) {
        try {
            return Math.abs(Double.parseDouble(a.replaceAll("[$, ]", ""))
                          - Double.parseDouble(b.replaceAll("[$, ]", ""))) <= 1;
        } catch (NumberFormatException e) { return false; }
    }
}
