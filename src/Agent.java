import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * One mind: how strongly it holds each proposition, and how hard each belief is to move.
 *
 * credence[i]     : -1 (confident it's false) ... 0 (unsure) ... +1 (confident it's true)
 * entrenchment[i] :  0 (moves freely) ... 1 (never moves)
 */
public class Agent {

    private final Web web;
    private final double[] credence;
    private final double[] entrenchment;
    private final double openness;

    /** A mind with random starting beliefs. */
    public Agent(Web web, Config config, Random rng) {
        this.web = web;
        this.credence = new double[web.size()];
        this.entrenchment = new double[web.size()];
        this.openness = config.openness;
        for (int i = 0; i < web.size(); i++) {
            credence[i] = rng.nextDouble() * 2 - 1;  // uniform in [-1, 1]
            entrenchment[i] = config.baseEntrenchment;
        }
    }

    // ------------------------------------------------------------------
    // Getters and setters
    // ------------------------------------------------------------------

    public double credence(int i) {
        return credence[i];
    }

    public void setCredence(int i, double value) {
        credence[i] = value;
    }

    public void setEntrenchment(int i, double value) {
        entrenchment[i] = value;
    }

    /** A COPY of all credences, so callers can't accidentally change this mind. */
    public double[] credences() {
        return credence.clone();
    }

    /**
     * How closely this mind matches a worldview, ignoring which "side" it's on:
     * 1.0 = every belief has the same sign as the worldview (or every one the opposite).
     */
    public double matchWith(Web web) {
        int same = 0;
        for (int i = 0; i < credence.length; i++) {
            if (Math.signum(credence[i]) == web.hiddenWorldview(i)) {
                same++;
            }
        }
        double fraction = (double) same / credence.length;
        return Math.max(fraction, 1 - fraction);
    }

    // ------------------------------------------------------------------
    // The core of the simulation
    // ------------------------------------------------------------------

    /**
     * How uncomfortable this mind is.
     *
     *   dissonance = - (sum over every linked pair i < j of  weight(i, j) * credence[i] * credence[j])
     *
     * Two supporting beliefs both held: negative term (comfortable).
     * Two beliefs in tension both held: positive term (uncomfortable).
     * Lower is more coherent.
     */
    public double dissonance() {
        // TODO (exercise 1)
        // Hints:
        //   - web.size() is the number of beliefs; web.weight(i, j) is the link between i and j.
        //   - Use two nested loops. Start the inner loop at j = i + 1 so each pair is
        //     counted once (j = 0 would count every link twice, and i == j isn't a link).
        //   - Don't forget the minus sign at the end.
        return 0;
    }

    /**
     * One round of settling: update every belief once, in a random order.
     *
     * For each belief i:
     *   pull   = sum over all j of weight(i, j) * credence[j]   (+ pressure[i] if pressure isn't null)
     *   target = tanh(gain * pull)
     *   credence[i] += (1 - entrenchment[i]) * openness * rate * (target - credence[i])
     *
     * @param pressure outside pushes on each belief (from an argument), or null for none
     * @return the biggest change made to any single belief this round
     */
    public double settleOneRound(Config config, Random rng, double[] pressure) {
        // TODO (exercise 2)
        // Steps:
        //   1. Make a List<Integer> holding 0, 1, ..., web.size() - 1.
        //   2. Shuffle it with Collections.shuffle(list, rng). Using OUR rng (not a new
        //      Random) is what makes runs reproducible.
        //   3. Keep a variable for the biggest change so far, starting at 0.
        //   4. For each i in the shuffled list:
        //        - add up pull from every j (a link of 0 adds nothing, so looping over all j is fine)
        //        - if pressure != null, add pressure[i]
        //        - target = Math.tanh(config.gain * pull)
        //        - work out the change, apply it to credence[i]
        //        - update the biggest change, using Math.abs: a move of -0.3 counts as 0.3
        //   5. Return the biggest change.
        // Note: update credence[i] immediately, so later beliefs in the same round see
        // the new value. (That's on purpose: it's how a mind actually works through
        // things one at a time, and it keeps settling stable.)
        return 0;
    }

    /**
     * Settle completely: keep calling settleOneRound until the biggest change in a round
     * is below config.tolerance, or config.maxRounds rounds have passed.
     *
     * @return how many rounds it took
     */
    public int settle(Config config, Random rng, double[] pressure) {
        // TODO (exercise 3)
        // A loop that calls settleOneRound, counts rounds, and stops on either condition.
        // About 6 lines. A while loop with a break works well.
        return 0;
    }
}
