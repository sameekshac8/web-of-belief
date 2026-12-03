/**
 * What an argument did to a mind, judged "the next morning".
 *
 * An ENUM is a type with a fixed list of possible values. A variable of type Outcome
 * can only ever be one of these five (or null), so a typo like "ABSORBD" is a compile
 * error instead of a silent bug, which it would be with plain Strings.
 *
 * Enums can have fields and methods, like a class. Each value carries a short
 * plain-English description.
 */
public enum Outcome {
    ABSORBED("the web pulled the target back; nothing lasting changed"),
    DEFLECTED("the target survived, but other beliefs changed to protect it (Lakatos's protective belt)"),
    MOVED("the target changed and stayed changed, with little else affected"),
    RIPPLE("the target changed and dragged several other beliefs with it"),
    CONVERSION("a large share of the whole worldview flipped at once"),
    BACKFIRE("the target ended up further from the argument than it started");

    private final String meaning;

    Outcome(String meaning) {
        this.meaning = meaning;
    }

    public String meaning() {
        return meaning;
    }
}
