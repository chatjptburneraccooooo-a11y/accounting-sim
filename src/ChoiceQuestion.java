// answer format: optionA;optionB;optionC;optionD=c
public class ChoiceQuestion extends Question {
    public ChoiceQuestion(int c, int l, String p, String a, String s) {
        super(c, l, p, a, s);
        if (!a.matches(".+;.+=[a-d]")) throw new IllegalArgumentException("Bad choice");
    }
    public String type() { return "C"; }
    public String[] options() { return answer.substring(0, answer.lastIndexOf('=')).split(";"); }
    public int score(String reply) { return answer.endsWith("=" + reply) ? 100 : 0; }
}
