import java.util.SplittableRandom;

/**
 * One mind: how strongly it holds each proposition, and how hard each belief is to move.
 *
 *   credence[i]     : -1 (confident it's false) ... 0 (unsure) ... +1 (confident it's true)
 *   entrenchment[i] :  0 (moves freely) ... 1 (never moves)
 *
 * PERFORMANCE NOTES (why the code looks the way it does)
 *
 * 1. Plain double[] and int[] everywhere. No List<Double>/List<Integer>: those store
 *    every number as a separate object ("boxing"), scattered around memory. Plain
 *    arrays sit in one contiguous block that the CPU reads very fast.
 *
 * 2. Each mind owns its own random number generator, seeded once. Two consequences:
 *    - Minds never share a generator, so thousands can settle IN PARALLEL with no locking.
 *    - Results are identical whether we run 1 thread or 8 (Checks proves this).
 *
 * 3. The update order array is allocated ONCE and reshuffled each round. Creating
 *    objects inside a loop that runs millions of times makes the garbage collector work hard.
 */
public final class Agent {

    private final Web web;
    private final double[] credence;
    private final double[] entrenchment;
    private final double openness;
    private final SplittableRandom rng;
    private final int[] order;

    /** A mind with random starting beliefs. The same seed always gives the same mind. */
    public Agent(Web web, Config config, long seed) {
        this.web = web;
        this.rng = new SplittableRandom(seed);
        this.openness = config.openness;
        int n = web.size();
        this.credence = new double[n];
        this.entrenchment = new double[n];
        this.order = new int[n];
        for (int i = 0; i < n; i++) {
            credence[i] = rng.nextDouble(-1.0, 1.0);
            entrenchment[i] = config.baseEntrenchment;
            order[i] = i;
        }
    }

    /**
     * A DEEP copy: the new mind gets its OWN arrays with the same numbers, so changing
     * one mind never affects the other. It shares only the web, which never changes.
     *
     * The trap this avoids, a SHALLOW copy:
     *     copy.credence = this.credence;   // both minds now point at the SAME array!
     * Arguing with the copy would silently rewrite the original too.
     *
     * The copy gets a fresh random generator from `seed`, so it's reproducible but
     * doesn't replay the original's random numbers.
     */
    public Agent copy(long seed) {
        return new Agent(this, seed);
    }

    private Agent(Agent original, long seed) {
        this.web = original.web;                          // shared on purpose: immutable
        this.credence = original.credence.clone();        // own copy
        this.entrenchment = original.entrenchment.clone(); // own copy
        this.openness = original.openness;
        this.rng = new SplittableRandom(seed);
        this.order = new int[credence.length];            // own scratch space
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
    }

    // ------------------------------------------------------------------
    // Getters and setters
    // ------------------------------------------------------------------

    /** Number of beliefs this mind holds. */
    public int size() {
        return credence.length;
    }

    public double credence(int i) {
        return credence[i];
    }

    public void setCredence(int i, double value) {
        credence[i] = value;
    }

    public void setEntrenchment(int i, double value) {
        entrenchment[i] = value;
    }

    /** A COPY of all credences, so callers can't change this mind by accident. */
    public double[] credences() {
        return credence.clone();
    }

    /**
     * How closely this mind matches the web's hidden worldview, ignoring which side
     * it's on: 1.0 = every belief has the same sign (or every one the opposite).
     */
    public double matchWithHiddenWorldview() {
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
     * How uncomfortable this mind is (lower = more coherent):
     *
     *   dissonance = - sum over every link (i, j) of  weight * credence[i] * credence[j]
     *
     * Every link is stored twice in the web (once from each end), so we only count
     * it from its smaller end (j > i), which counts each link exactly once.
     */
    public double dissonance() {
        int[] start = web.start;
        int[] neighbor = web.neighbor;
        double[] weight = web.weight;

        double total = 0;
        for (int i = 0; i < credence.length; i++) {
            for (int k = start[i]; k < start[i + 1]; k++) {
                int j = neighbor[k];
                if (j > i) {
                    total += weight[k] * credence[i] * credence[j];
                }
            }
        }
        return -total;
    }

    /**
     * One round of settling: update every belief once, in a fresh random order.
     *
     * For each belief i:
     *   pull   = sum over i's neighbors j of weight * credence[j]   (+ pressure[i])
     *   target = tanh(gain * pull)
     *   credence[i] += (1 - entrenchment[i]) * openness * rate * (target - credence[i])
     *
     * @param pressure outside pushes on each belief (from an argument), or null for none
     * @return the biggest change made to any single belief this round
     */
    public double settleOneRound(Config config, double[] pressure) {
        shuffleOrder();
        return settleInOrder(config, pressure, order);
    }

    /**
     * Fisher-Yates shuffle: walk backwards, swapping each slot with a random earlier
     * one (or itself). Every ordering is equally likely, it takes one pass, and it
     * creates no new objects.
     */
    private void shuffleOrder() {
        for (int i = order.length - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            int tmp = order[i];
            order[i] = order[j];
            order[j] = tmp;
        }
    }

    /**
     * The update itself, in a given order. Package-private so Checks can feed the
     * exact same order to the slow reference version and compare results.
     */
    double settleInOrder(Config config, double[] pressure, int[] updateOrder) {
        // Copy fields into local variables: short names for the formula, and the
        // compiler can keep them in CPU registers during the loop.
        int[] start = web.start;
        int[] neighbor = web.neighbor;
        double[] weight = web.weight;
        double gain = config.gain;
        double step = openness * config.rate;

        double biggestChange = 0;
        for (int i : updateOrder) {
            double pull = (pressure == null) ? 0 : pressure[i];
            for (int k = start[i]; k < start[i + 1]; k++) {
                pull += weight[k] * credence[neighbor[k]];
            }
            double target = Math.tanh(gain * pull);
            double change = (1 - entrenchment[i]) * step * (target - credence[i]);
            credence[i] += change;  // updated immediately: later beliefs this round see it
            biggestChange = Math.max(biggestChange, Math.abs(change));
        }
        return biggestChange;
    }

    /**
     * Settle completely: repeat rounds until no belief moves more than
     * config.tolerance, or config.maxRounds have passed.
     *
     * @return how many rounds it took
     */
    public int settle(Config config, double[] pressure) {
        int rounds = 0;
        while (rounds < config.maxRounds) {
            double biggestChange = settleOneRound(config, pressure);
            rounds++;
            if (biggestChange < config.tolerance) {
                break;
            }
        }
        return rounds;
    }
}
