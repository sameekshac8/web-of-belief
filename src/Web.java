import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * The web of belief: a set of propositions and the links between them.
 *
 * weight(i, j) > 0  : i and j SUPPORT each other
 * weight(i, j) < 0  : i and j are in TENSION
 * weight(i, j) == 0 : unrelated
 *
 * Links are symmetric: weight(i, j) == weight(j, i). A belief never links to itself.
 *
 * Stored as a plain 2D array (an "adjacency matrix"). With 30 propositions that's
 * only 900 numbers, so simplicity wins over cleverness here.
 */
public class Web {

    private final int size;
    private final double[][] weights;

    /**
     * The worldview the web was built around. Holding exactly these signs
     * (or exactly the opposite) is the most coherent position possible when
     * frustration is 0. Agents never see this; it's for us, to check results.
     */
    private final int[] hiddenWorldview;

    /** An empty web with no links. Useful for building tiny webs by hand in tests. */
    public Web(int size) {
        this.size = size;
        this.weights = new double[size][size];
        this.hiddenWorldview = new int[size];
        Arrays.fill(hiddenWorldview, 1);
    }

    /**
     * Generates a random web with a core and a periphery.
     *
     * Step 1, shape: "preferential attachment". Each new belief links to existing
     *   beliefs, preferring ones that already have many links. A few beliefs become
     *   hubs (the core) and most stay lightly connected (the periphery). Nobody
     *   chooses the core; it emerges, the way Quine pictured it.
     *
     * Step 2, signs: pick a random hidden worldview (+1 or -1 for each belief),
     *   then set every link's sign so that worldview is perfectly coherent.
     *
     * Step 3, mess: flip each link's sign with probability `frustration`.
     */
    public static Web generate(Config config, Random rng) {
        int p = config.propositions;
        int m = config.edgesPerNewBelief;
        if (m + 1 > p) {
            throw new IllegalArgumentException("Need more propositions than edgesPerNewBelief");
        }

        Web web = new Web(p);
        for (int i = 0; i < p; i++) {
            web.hiddenWorldview[i] = rng.nextBoolean() ? 1 : -1;
        }

        // Every time a belief gains a link, it goes into this list once more.
        // Picking a random entry therefore picks beliefs in proportion to how
        // many links they already have. That's the whole preferential-attachment trick.
        List<Integer> linkEnds = new ArrayList<>();

        // Start with a small, fully connected seed of m + 1 beliefs.
        for (int i = 0; i <= m; i++) {
            for (int j = 0; j < i; j++) {
                web.connectRandomly(i, j, config, rng);
                linkEnds.add(i);
                linkEnds.add(j);
            }
        }

        // Add the remaining beliefs one at a time.
        for (int newBelief = m + 1; newBelief < p; newBelief++) {
            Set<Integer> targets = new LinkedHashSet<>();
            while (targets.size() < m) {
                targets.add(linkEnds.get(rng.nextInt(linkEnds.size())));
            }
            for (int target : targets) {
                web.connectRandomly(newBelief, target, config, rng);
                linkEnds.add(newBelief);
                linkEnds.add(target);
            }
        }
        return web;
    }

    private void connectRandomly(int i, int j, Config config, Random rng) {
        double strength = config.minEdgeStrength
                + rng.nextDouble() * (config.maxEdgeStrength - config.minEdgeStrength);
        int sign = hiddenWorldview[i] * hiddenWorldview[j];
        if (rng.nextDouble() < config.frustration) {
            sign = -sign;
        }
        setWeight(i, j, sign * strength);
    }

    /** Sets the link between i and j (both directions). */
    public void setWeight(int i, int j, double weight) {
        if (i == j) {
            throw new IllegalArgumentException("A belief can't link to itself");
        }
        weights[i][j] = weight;
        weights[j][i] = weight;
    }

    public double weight(int i, int j) {
        return weights[i][j];
    }

    public int size() {
        return size;
    }

    public int hiddenWorldview(int i) {
        return hiddenWorldview[i];
    }

    /** How load-bearing a belief is: the total strength of all its links. */
    public double centrality(int i) {
        double total = 0;
        for (int j = 0; j < size; j++) {
            total += Math.abs(weights[i][j]);
        }
        return total;
    }

    /** Belief indices, most central first. */
    public Integer[] beliefsByCentrality() {
        Integer[] order = new Integer[size];
        for (int i = 0; i < size; i++) {
            order[i] = i;
        }
        Arrays.sort(order, Comparator.comparingDouble((Integer i) -> centrality(i)).reversed());
        return order;
    }

    /** Number of links (each counted once). */
    public int linkCount() {
        int count = 0;
        for (int i = 0; i < size; i++) {
            for (int j = i + 1; j < size; j++) {
                if (weights[i][j] != 0) {
                    count++;
                }
            }
        }
        return count;
    }

    /** Number of links that are tensions (negative). */
    public int tensionCount() {
        int count = 0;
        for (int i = 0; i < size; i++) {
            for (int j = i + 1; j < size; j++) {
                if (weights[i][j] < 0) {
                    count++;
                }
            }
        }
        return count;
    }
}
