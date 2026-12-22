// answer format: Label:100;Label:200
public class StatementQuestion extends Question {
    public StatementQuestion(int c, int l, String p, String a, String s) {
        super(c, l, p, a, s);
        for (String line : a.split(";")) Double.parseDouble(line.split(":")[1]);
    }
    public String type() { return "S"; }
    public String[] options() {
        String[] rows = answer.split(";");
        for (int i = 0; i < rows.length; i++) rows[i] = rows[i].split(":")[0];
        return rows;
    }
    public int score(String reply) {
        String[] right = answer.split(";"), mine = reply.split(";", -1);
        int hits = 0;
        for (int i = 0; i < right.length && i < mine.length; i++)
            if (same(right[i].split(":")[1], mine[i])) hits++;
        return 100 * hits / right.length;
    }
}

