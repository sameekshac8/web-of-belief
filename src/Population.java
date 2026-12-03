import java.util.stream.IntStream;

/**
 * Many minds sharing one web of logic.
 *
 * Memory: the web is stored ONCE and shared by every mind. Each mind only needs its
 * own credence and entrenchment arrays, so 10,000 minds x 1,000 beliefs is about
 * 160 MB of numbers, not 10,000 copies of the web.
 *
 * Speed: minds don't affect each other while settling, so they can settle on all
 * CPU cores at once. IntStream.range(0, n).parallel() splits the indices
 * 0..n-1 across the machine's cores (Java's "fork/join common pool").
 *
 * Reproducibility: mind i always gets the seed seedFor(baseSeed, i), and owns its
 * own random generator. Which thread runs which mind, and in what order, cannot
 * change any result.
 */
public final class Population {

    private final Agent[] minds;

    public Population(Web web, Config config, int count, long baseSeed) {
        minds = new Agent[count];
        // Building minds is independent too, so it can also go in parallel.
        // Each index writes only its own slot of the array, so threads never collide.
        IntStream.range(0, count).parallel()
                .forEach(i -> minds[i] = new Agent(web, config, seedFor(baseSeed, i)));
    }

    /**
     * A well-spread seed for mind i. Multiplying by the "golden ratio" constant
     * 0x9E3779B97F4A7C15 scatters neighboring indices far apart, and SplittableRandom
     * scrambles the result further.
     */
    static long seedFor(long baseSeed, int i) {
        return baseSeed ^ (i * 0x9E3779B97F4A7C15L);
    }

    public int size() {
        return minds.length;
    }

    public Agent mind(int i) {
        return minds[i];
    }

    /**
     * Settles every mind.
     *
     * @param parallel true = use all cores; false = one core (for comparison)
     * @return rounds[i] = how many rounds mind i needed
     */
    public int[] settleAll(Config config, boolean parallel) {
        int[] rounds = new int[minds.length];
        IntStream indices = IntStream.range(0, minds.length);
        if (parallel) {
            indices = indices.parallel();
        }
        indices.forEach(i -> rounds[i] = minds[i].settle(config, null));
        return rounds;
    }

    /**
     * A single number summarizing every belief of every mind. If two runs give the
     * same fingerprint, they almost certainly produced identical results.
     */
    public double fingerprint() {
        double total = 0;
        for (int m = 0; m < minds.length; m++) {
            double[] c = minds[m].credences();
            for (int i = 0; i < c.length; i++) {
                total += c[i] * (1 + (m * 31 + i) % 97);  // weighting makes swaps visible
            }
        }
        return total;
    }
}
