import java.util.Arrays;

/**
 * Speed tests. Run with:  ./bench.sh
 *
 * HOW TO BENCHMARK JAVA HONESTLY
 * - Warm up first. Java starts by interpreting code, then compiles the hot parts to
 *   fast machine code while running (the "JIT" compiler). The first runs are slow
 *   and misleading, so we throw them away.
 * - Repeat and take the MEDIAN, not the average: one hiccup (the garbage collector,
 *   another app) shouldn't distort the result.
 * - Measure with System.nanoTime(), which is made for measuring durations.
 *
 * Part 1: one settling round, sparse (now) vs. dense grid (before), as the web grows.
 * Part 2: a whole population settling completely, one core vs. all cores.
 */
public class Benchmark {

    public static void main(String[] args) {
        System.out.printf("Cores available: %d%n%n", Runtime.getRuntime().availableProcessors());
        singleMind();
        population(10_000, 1_000);
    }

    private static void singleMind() {
        System.out.println("=== Part 1: one settling round, as the web grows ===");
        System.out.printf("%9s %9s | %12s %10s | %12s %10s | %8s%n",
                "beliefs", "links", "sparse (ms)", "memory", "dense (ms)", "memory", "speedup");

        for (int p : new int[] {30, 300, 3_000, 10_000, 100_000}) {
            Config config = new Config();
            config.propositions = p;
            Web web = Web.generate(config, 1);
            Agent mind = new Agent(web, config, 1);
            int[] order = new int[p];
            for (int i = 0; i < p; i++) {
                order[i] = i;
            }

            double sparseMs = medianMs(() -> mind.settleInOrder(config, null, order), p);

            // The dense grid needs p*p*8 bytes. Past 10,000 beliefs that's > 800 MB, so skip it.
            String denseTime = "skipped";
            String denseSpeedup = "-";
            long denseBytes = 8L * p * p;
            if (p <= 10_000) {
                double[][] grid = DenseReference.toGrid(web);
                double[] credence = mind.credences();
                double[] entrench = new double[p];
                Arrays.fill(entrench, config.baseEntrenchment);
                double denseMs = medianMs(() -> DenseReference.settleInOrder(
                        grid, credence, entrench, config.openness, config, null, order), p);
                denseTime = String.format("%.4f", denseMs);
                denseSpeedup = String.format("%.0fx", denseMs / sparseMs);
            }
            System.out.printf("%9d %9d | %12.4f %10s | %12s %10s | %8s%n",
                    p, web.linkCount(), sparseMs, mb(web.memoryBytes()),
                    denseTime, mb(denseBytes), denseSpeedup);
        }
        System.out.println();
    }

    private static void population(int minds, int beliefs) {
        System.out.printf("=== Part 2: %,d minds x %,d beliefs, settle completely ===%n", minds, beliefs);
        Config config = new Config();
        config.propositions = beliefs;
        Web web = Web.generate(config, 1);

        // Warm-up on a small population so both timings below use compiled code.
        new Population(web, config, 200, 7).settleAll(config, true);

        long t0 = System.nanoTime();
        Population serial = new Population(web, config, minds, 2026);
        int[] rounds = serial.settleAll(config, false);
        double serialSec = (System.nanoTime() - t0) / 1e9;

        long t1 = System.nanoTime();
        Population parallel = new Population(web, config, minds, 2026);
        parallel.settleAll(config, true);
        double parallelSec = (System.nanoTime() - t1) / 1e9;

        long totalRounds = 0;
        for (int r : rounds) {
            totalRounds += r;
        }
        long beliefUpdates = totalRounds * beliefs;
        long perMindBytes = 16L * beliefs + 4L * beliefs;  // credence + entrenchment + order

        System.out.printf("average rounds to settle: %.1f%n", (double) totalRounds / minds);
        System.out.printf("one core:   %6.2f s%n", serialSec);
        System.out.printf("all cores:  %6.2f s   (%.1fx faster)%n", parallelSec, serialSec / parallelSec);
        System.out.printf("throughput: %,.0f belief updates per second%n", beliefUpdates / parallelSec);
        System.out.printf("memory: web %s shared + %s for all minds%n",
                mb(web.memoryBytes()), mb(perMindBytes * minds));
        System.out.printf("identical results on 1 core and all cores: %b%n",
                serial.fingerprint() == parallel.fingerprint());
    }

    /** Runs the task many times after a warm-up and returns the median time in ms. */
    private static double medianMs(Runnable task, int size) {
        int repeats = size <= 3_000 ? 200 : 15;
        for (int i = 0; i < Math.min(repeats, 30); i++) {
            task.run();  // warm-up: let the JIT compile it
        }
        double[] times = new double[repeats];
        for (int i = 0; i < repeats; i++) {
            long t = System.nanoTime();
            task.run();
            times[i] = (System.nanoTime() - t) / 1e6;
        }
        Arrays.sort(times);
        return times[repeats / 2];
    }

    private static String mb(long bytes) {
        if (bytes < 1_000_000) {
            return String.format("%.0f KB", bytes / 1e3);
        }
        return String.format("%.0f MB", bytes / 1e6);
    }
}
