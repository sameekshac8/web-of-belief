/**
 * Everything that happened in one debate, captured at three moments:
 *
 *   before   : the listener's settled beliefs before the argument
 *   inRoom   : after settling WITH the argument's pressure (the arguer is present)
 *   morning  : after settling again WITHOUT it (the arguer has gone home)
 *
 * A record again. One caution: records are only "shallowly" immutable. The fields
 * can't be reassigned, but the arrays they point to could still be edited. Debate
 * hands in fresh copies that nobody else holds, so in practice nothing can change them.
 */
public record DebateReport(
        Argument argument,
        double[] before,
        double[] inRoom,
        double[] morning,
        double dissonanceBefore,
        double dissonanceInRoom,
        double dissonanceMorning,
        int roundsInRoom,
        int roundsMorning,
        int rippleSize,
        int flipped,
        Outcome outcome) {

    /** How far the target moved in the argument's direction while in the room. */
    public double targetShiftInRoom() {
        int t = argument.target();
        return argument.direction() * (inRoom[t] - before[t]);
    }

    /** How far the target moved in the argument's direction, as of the next morning. */
    public double targetShiftMorning() {
        int t = argument.target();
        return argument.direction() * (morning[t] - before[t]);
    }

    /**
     * Conceded in the room, reverted by morning: how much of the in-room movement was
     * lost overnight. 0 = everything stuck; equal to targetShiftInRoom() = all of it was lost.
     */
    public double revertGap() {
        return targetShiftInRoom() - targetShiftMorning();
    }
}
