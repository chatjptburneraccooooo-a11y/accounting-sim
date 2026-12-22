import java.util.*;

// answer format: D:Account:100;C:Account:100
public class JournalQuestion extends Question {
    public JournalQuestion(int c, int l, String p, String a, String s) {
        super(c, l, p, a, s);
        double balance = 0;
        for (String line : a.split(";")) {
            String[] x = line.split(":");
            if (x.length != 3 || !(x[0].equals("D") || x[0].equals("C")))
                throw new IllegalArgumentException("Bad journal line");
            balance += (x[0].equals("D") ? 1 : -1) * Double.parseDouble(x[2]);
        }
        if (Math.abs(balance) > 1) throw new IllegalArgumentException("Entry does not balance");
    }
    public String type() { return "J"; }
    public String[] options() {   // correct accounts mixed with extra choices, in A-Z order
        Set<String> accounts = new TreeSet<>(Arrays.asList(
            "Cash", "Accounts Receivable", "Accounts Payable", "Revenue", "Inventory", "Equipment",
            "Unearned Revenue", "Retained Earnings", "Common Shares", "Interest Expense"));
        for (String line : answer.split(";")) accounts.add(line.split(":")[1]);
        return accounts.toArray(new String[0]);
    }
    public int score(String reply) {
        String[] right = answer.split(";");
        List<String> mine = new ArrayList<>(Arrays.asList(reply.split(";")));
        int entered = mine.size(), hits = 0;
        for (String r : right) {
            String[] x = r.split(":");
            for (int i = 0; i < mine.size(); i++) {
                String[] y = mine.get(i).split(":");
                if (y.length == 3 && x[0].equals(y[0]) && x[1].equalsIgnoreCase(y[1]) && same(x[2], y[2])) {
                    hits++; mine.remove(i); break;
                }
            }
        }
        return 100 * hits / Math.max(right.length, entered); // extra lines lose marks
    }
}

