/**
 * The original, simple version of the math: the web as a full grid (double[n][n]).
 *
 * It's slow and memory-hungry, but it's so straightforward that it's easy to
 * trust. That makes it the perfect thing to CHECK the fast version against:
 * Checks feeds both versions the same input and demands the same answer.
 * Benchmark also uses it as the "before" in before-and-after.
 *
 * This is a standard engineering pattern: keep a "reference implementation" that's
 * obviously correct, and test the optimized one against it.
 */
public final class DenseReference {

    private DenseReference() {}  // only static methods; nobody needs to create one

    /** Expands a sparse web into a full grid. Uses n*n*8 bytes: ~800 MB at n = 10,000. */
    public static double[][] toGrid(Web web) {
        int n = web.size();
        double[][] grid = new double[n][n];
        for (int i = 0; i < n; i++) {
            for (int k = web.start[i]; k < web.start[i + 1]; k++) {
                grid[i][web.neighbor[k]] = web.weight[k];
            }
        }
        return grid;
    }

    public static double dissonance(double[][] grid, double[] credence) {
        double total = 0;
        for (int i = 0; i < grid.length; i++) {
            for (int j = i + 1; j < grid.length; j++) {
                total += grid[i][j] * credence[i] * credence[j];
            }
        }
        return -total;
    }

    /** Same formula as Agent.settleInOrder, but looping over the whole grid row. */
    public static double settleInOrder(double[][] grid, double[] credence, double[] entrenchment,
                                       double openness, Config config, double[] pressure,
                                       int[] order) {
        double biggestChange = 0;
        for (int i : order) {
            double pull = (pressure == null) ? 0 : pressure[i];
            for (int j = 0; j < grid.length; j++) {
                pull += grid[i][j] * credence[j];
            }
            double target = Math.tanh(config.gain * pull);
            double change = (1 - entrenchment[i]) * openness * config.rate * (target - credence[i]);
            credence[i] += change;
            biggestChange = Math.max(biggestChange, Math.abs(change));
        }
        return biggestChange;
    }
}
