/**
 * Runs one argument against one mind: in the room, then the next morning.
 *
 *   1. Record the listener's (already settled) beliefs.
 *   2. IN THE ROOM: settle with outside pressure on the target belief.
 *   3. THE NEXT MORNING: settle again with no pressure.
 *   4. Compare before vs. morning and name the outcome.
 *
 * Note: argue() CHANGES the listener, like a real conversation would. To try several
 * arguments on the same mind, argue against copies (see Agent.copy).
 */
public final class Debate {

    private Debate() {}

    public static DebateReport argue(Agent listener, Argument argument, Config config) {
        double[] before = listener.credences();
        double dissonanceBefore = listener.dissonance();

        // In the room: the argument is an outside push on one belief.
        double[] pressure = new double[listener.size()];
        pressure[argument.target()] = argument.strength() * argument.direction();
        int roundsInRoom = listener.settle(config, pressure);
        double[] inRoom = listener.credences();
        double dissonanceInRoom = listener.dissonance();

        // The next morning: the push is gone. Whatever the web pulls back, it pulls back.
        int roundsMorning = listener.settle(config, null);
        double[] morning = listener.credences();
        double dissonanceMorning = listener.dissonance();

        int t = argument.target();
        int rippleSize = 0;
        int flipped = 0;
        for (int i = 0; i < before.length; i++) {
            boolean changed = Math.abs(morning[i] - before[i]) > config.changeThreshold;
            if (i != t && changed) {
                rippleSize++;
            }
            // A "flip" must cross zero AND be a real change, not jitter around 0.
            if (changed && Math.signum(morning[i]) != Math.signum(before[i])) {
                flipped++;
            }
        }

        double shift = argument.direction() * (morning[t] - before[t]);
        Outcome outcome = classify(shift, rippleSize, flipped, before.length, config);

        return new DebateReport(argument, before, inRoom, morning,
                dissonanceBefore, dissonanceInRoom, dissonanceMorning,
                roundsInRoom, roundsMorning, rippleSize, flipped, outcome);
    }

    /**
     * Names the outcome. The ORDER of the checks matters: a conversion also moves the
     * target, so it must be checked first, or it would be reported as a mere RIPPLE.
     *
     * @param shift how far the target moved in the argument's direction (negative = away)
     */
    static Outcome classify(double shift, int rippleSize, int flipped, int beliefs, Config config) {
        if (flipped >= config.conversionFraction * beliefs) {
            return Outcome.CONVERSION;
        }
        if (shift <= -config.changeThreshold) {
            return Outcome.BACKFIRE;
        }
        if (shift < config.changeThreshold) {
            // The target held. Did the mind pay for that by changing something else?
            return rippleSize > 0 ? Outcome.DEFLECTED : Outcome.ABSORBED;
        }
        if (rippleSize >= config.rippleMinimum) {
            return Outcome.RIPPLE;
        }
        return Outcome.MOVED;
    }
}
