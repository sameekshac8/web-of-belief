/**
 * One argument: push belief `target` toward `direction` (+1 = "it's true",
 * -1 = "it's false") with a given `strength`.
 *
 * This is a RECORD (Java 16+): a class whose whole job is to hold some values.
 * Java writes the constructor, the getters (target(), direction(), strength()),
 * equals(), hashCode() and toString() for us. Records are immutable: once made,
 * an Argument can never change.
 */
public record Argument(int target, int direction, double strength) {

    /**
     * A "compact constructor": runs before the fields are set, and is the place to
     * reject bad values. A record that can't be built wrong can't be used wrong.
     */
    public Argument {
        if (direction != 1 && direction != -1) {
            throw new IllegalArgumentException("direction must be +1 or -1, got " + direction);
        }
        if (strength < 0) {
            throw new IllegalArgumentException("strength can't be negative, got " + strength);
        }
    }

    /** An argument against whatever the listener currently believes about `target`. */
    public static Argument against(Agent listener, int target, double strength) {
        int direction = listener.credence(target) >= 0 ? -1 : 1;
        return new Argument(target, direction, strength);
    }
}
