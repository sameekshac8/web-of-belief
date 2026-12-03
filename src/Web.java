import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * The web of belief: propositions and the weighted links between them.
 *
 *   weight > 0 : the two beliefs SUPPORT each other
 *   weight < 0 : the two beliefs are in TENSION
 *   no link    : unrelated
 *
 * ---------------------------------------------------------------------------
 * STORAGE: "compressed sparse rows" (CSR)
 * ---------------------------------------------------------------------------
 * A web of 10,000 beliefs has about 20,000 links, but a full grid
 * (double[10000][10000]) has 100,000,000 slots: 800 MB that is 99.98% zeros.
 * Looping over a row of the grid also visits 10,000 slots to find about 4 real links.
 *
 * CSR stores ONLY the real links, in three flat arrays:
 *
 *   neighbor[] : who each link points to, all of belief 0's links first, then belief 1's...
 *   weight[]   : the strength of each of those links (same positions)
 *   start[]    : where each belief's links begin. Belief i's links are at positions
 *                start[i], start[i]+1, ..., start[i+1]-1
 *
 * Example: 0 supports 1 (0.5), 0 is in tension with 2 (-0.8), and 1 supports 2 (0.3):
 *
 *   belief:      0          1          2
 *   start    = [ 0,         2,         4,         6 ]
 *   neighbor = [ 1,  2,     0,  2,     0,   1 ]
 *   weight   = [.5, -.8,   .5, .3,   -.8,  .3 ]
 *
 * Every link appears twice (once from each end), because the loops in Agent ask
 * "who are MY neighbors?" for every belief.
 *
 * Memory: 12 bytes per link-end instead of 8 bytes per grid cell, so a
 * 10,000-belief web is about 0.5 MB instead of 800 MB. Time: a settling round
 * does work proportional to the number of LINKS, not beliefs squared.
 * ---------------------------------------------------------------------------
 *
 * The arrays are package-private (no `private`) so Agent's hot loops can read them
 * directly. They're `final` and never modified after construction, so this is safe.
 * It's a deliberate trade of a little encapsulation for speed and clarity.
 */
public final class Web {

    final int size;
    final int[] start;
    final int[] neighbor;
    final double[] weight;

    private final int linkCount;

    /**
     * The worldview the web was generated around: holding exactly these signs
     * (or exactly the opposite) is the most coherent position when frustration is 0.
     * Agents never see this. It's for us, to check results.
     */
    private final int[] hiddenWorldview;

    // ------------------------------------------------------------------
    // Construction
    // ------------------------------------------------------------------

    /** Builds the CSR arrays from a plain list of links (from[k], to[k], w[k]). */
    private Web(int size, int[] from, int[] to, double[] w, int links, int[] hiddenWorldview) {
        this.size = size;
        this.linkCount = links;
        this.hiddenWorldview = hiddenWorldview;

        // Pass 1: count each belief's links.
        int[] degree = new int[size];
        for (int k = 0; k < links; k++) {
            degree[from[k]]++;
            degree[to[k]]++;
        }

        // Pass 2: running total ("prefix sum") turns counts into start positions.
        start = new int[size + 1];
        for (int i = 0; i < size; i++) {
            start[i + 1] = start[i] + degree[i];
        }

        // Pass 3: drop each link into both ends' sections. `next[i]` is the next free
        // slot in belief i's section.
        neighbor = new int[2 * links];
        weight = new double[2 * links];
        int[] next = Arrays.copyOf(start, size);
        for (int k = 0; k < links; k++) {
            int a = from[k];
            int b = to[k];
            neighbor[next[a]] = b;
            weight[next[a]++] = w[k];
            neighbor[next[b]] = a;
            weight[next[b]++] = w[k];
        }
    }

    /**
     * Generates a random web with a core and a periphery.
     *
     * Shape, "preferential attachment": each new belief links to existing ones,
     *   preferring those that already have many links, so a few hubs (the core) emerge.
     * Signs: pick a random hidden worldview, then sign every link so that worldview is
     *   perfectly coherent.
     * Mess: flip each link's sign with probability `frustration`.
     *
     * Runs in time proportional to the number of links, so 100,000 beliefs is fine.
     */
    public static Web generate(Config config, long seed) {
        int p = config.propositions;
        int m = config.edgesPerNewBelief;
        if (m + 1 > p) {
            throw new IllegalArgumentException("Need more propositions than edgesPerNewBelief");
        }
        SplittableRandom rng = new SplittableRandom(seed);

        int[] hidden = new int[p];
        for (int i = 0; i < p; i++) {
            hidden[i] = rng.nextBoolean() ? 1 : -1;
        }

        // We know the exact number of links in advance, so plain arrays, no resizing.
        int maxLinks = m * (m + 1) / 2 + (p - m - 1) * m;
        int[] from = new int[maxLinks];
        int[] to = new int[maxLinks];
        double[] w = new double[maxLinks];
        int links = 0;

        // Every time a belief gains a link, it goes into linkEnds once more. Picking a
        // random entry therefore picks beliefs in proportion to their number of links.
        int[] linkEnds = new int[2 * maxLinks];
        int ends = 0;

        // Seed: m + 1 beliefs, all connected to each other.
        for (int i = 0; i <= m; i++) {
            for (int j = 0; j < i; j++) {
                from[links] = i;
                to[links] = j;
                w[links++] = randomWeight(i, j, hidden, config, rng);
                linkEnds[ends++] = i;
                linkEnds[ends++] = j;
            }
        }

        // Add the rest one at a time. `chosen` is a tiny array (m is about 2), so checking
        // "already chosen?" with a loop is faster than a HashSet, which would box every int.
        int[] chosen = new int[m];
        for (int newBelief = m + 1; newBelief < p; newBelief++) {
            int count = 0;
            while (count < m) {
                int candidate = linkEnds[rng.nextInt(ends)];
                if (!contains(chosen, count, candidate)) {
                    chosen[count++] = candidate;
                }
            }
            for (int c = 0; c < m; c++) {
                from[links] = newBelief;
                to[links] = chosen[c];
                w[links++] = randomWeight(newBelief, chosen[c], hidden, config, rng);
                linkEnds[ends++] = newBelief;
                linkEnds[ends++] = chosen[c];
            }
        }
        return new Web(p, from, to, w, links, hidden);
    }

    private static double randomWeight(int i, int j, int[] hidden, Config config, SplittableRandom rng) {
        double strength = config.minEdgeStrength
                + rng.nextDouble() * (config.maxEdgeStrength - config.minEdgeStrength);
        int sign = hidden[i] * hidden[j];
        if (rng.nextDouble() < config.frustration) {
            sign = -sign;
        }
        return sign * strength;
    }

    private static boolean contains(int[] array, int length, int value) {
        for (int i = 0; i < length; i++) {
            if (array[i] == value) {
                return true;
            }
        }
        return false;
    }

    /**
     * Builds a small web by hand, for tests and for real hand-written webs later.
     *
     *   Web web = new Web.Builder(3).link(0, 1, 0.5).link(1, 2, -0.8).build();
     *
     * Each method returns `this`, so calls can be chained ("fluent" style).
     */
    public static final class Builder {
        private final int size;
        private final int[] hidden;
        private int[] from = new int[8];
        private int[] to = new int[8];
        private double[] w = new double[8];
        private int links = 0;
        private final Set<Long> seen = new HashSet<>();  // fine here: building is not a hot path

        public Builder(int size) {
            this.size = size;
            this.hidden = new int[size];
            Arrays.fill(hidden, 1);
        }

        public Builder link(int i, int j, double weight) {
            if (i == j) {
                throw new IllegalArgumentException("A belief can't link to itself");
            }
            long key = (long) Math.min(i, j) * size + Math.max(i, j);
            if (!seen.add(key)) {
                throw new IllegalArgumentException("Link " + i + "-" + j + " added twice");
            }
            if (links == from.length) {
                // Full: double the capacity. This is exactly what ArrayList does inside.
                from = Arrays.copyOf(from, links * 2);
                to = Arrays.copyOf(to, links * 2);
                w = Arrays.copyOf(w, links * 2);
            }
            from[links] = i;
            to[links] = j;
            w[links++] = weight;
            return this;
        }

        public Builder hidden(int i, int sign) {
            hidden[i] = sign;
            return this;
        }

        public Web build() {
            return new Web(size, from, to, w, links, hidden.clone());
        }
    }

    // ------------------------------------------------------------------
    // Questions about the web
    // ------------------------------------------------------------------

    public int size() {
        return size;
    }

    public int linkCount() {
        return linkCount;
    }

    public int hiddenWorldview(int i) {
        return hiddenWorldview[i];
    }

    /** The link weight between i and j, or 0 if unlinked. Scans i's links: fine for tests, not for hot loops. */
    public double weight(int i, int j) {
        for (int k = start[i]; k < start[i + 1]; k++) {
            if (neighbor[k] == j) {
                return weight[k];
            }
        }
        return 0;
    }

    /** How load-bearing a belief is: the total strength of its links. */
    public double centrality(int i) {
        double total = 0;
        for (int k = start[i]; k < start[i + 1]; k++) {
            total += Math.abs(weight[k]);
        }
        return total;
    }

    /** Number of links that are tensions (each link counted once). */
    public int tensionCount() {
        int count = 0;
        for (int i = 0; i < size; i++) {
            for (int k = start[i]; k < start[i + 1]; k++) {
                if (neighbor[k] > i && weight[k] < 0) {
                    count++;
                }
            }
        }
        return count;
    }

    /** Belief indices, most central first. (Uses Integer[] because it's called rarely.) */
    public Integer[] beliefsByCentrality() {
        double[] c = new double[size];
        Integer[] order = new Integer[size];
        for (int i = 0; i < size; i++) {
            c[i] = centrality(i);
            order[i] = i;
        }
        Arrays.sort(order, Comparator.comparingDouble((Integer i) -> c[i]).reversed());
        return order;
    }

    /** Approximate memory used by the link arrays, in bytes. */
    public long memoryBytes() {
        return 4L * start.length + 4L * neighbor.length + 8L * weight.length;
    }
}
