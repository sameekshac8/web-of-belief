import java.util.SplittableRandom;

/**
 * Self-checks. Run with:  ./check.sh
 *
 * Three kinds of check:
 *   1. Tiny hand-built cases where we know the exact answer.
 *   2. The fast sparse code vs. the slow, obviously-correct DenseReference on many
 *      random webs. They must agree.
 *   3. Reproducibility: same seed gives the same result, and parallel gives exactly
 *      the same result as one core.
 */
public class Checks {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        Config config = new Config();

        // ---------------- 1. Known answers ----------------

        Web pair = new Web.Builder(2).link(0, 1, 0.5).build();
        Agent a = new Agent(pair, config, 1);
        a.setCredence(0, 1);
        a.setCredence(1, 1);
        check("supporting beliefs both held -> dissonance -0.5", close(a.dissonance(), -0.5));
        a.setCredence(1, -1);
        check("supporting beliefs, one rejected -> dissonance +0.5", close(a.dissonance(), 0.5));

        Web tense = new Web.Builder(2).link(0, 1, -0.8).build();
        Agent b = new Agent(tense, config, 1);
        b.setCredence(0, 1);
        b.setCredence(1, 1);
        check("beliefs in tension both held -> dissonance +0.8", close(b.dissonance(), 0.8));

        Web triangle = new Web.Builder(3).link(0, 1, 1).link(1, 2, 1).link(0, 2, 1).build();
        Agent c = new Agent(triangle, config, 1);
        for (int i = 0; i < 3; i++) {
            c.setCredence(i, 1);
        }
        check("triangle of support, all held -> dissonance -3 (each link counted once)",
                close(c.dissonance(), -3));

        Web chain = new Web.Builder(2).link(0, 1, 1).build();
        Agent frozen = new Agent(chain, config, 1);
        frozen.setCredence(0, 0.7);
        frozen.setCredence(1, -0.9);
        frozen.setEntrenchment(0, 1.0);
        frozen.settleOneRound(config, null);
        check("entrenchment 1.0 -> belief doesn't move", close(frozen.credence(0), 0.7));
        check("...but its un-entrenched neighbor does", !close(frozen.credence(1), -0.9));

        Agent lean = new Agent(chain, config, 1);
        lean.setCredence(0, 1);
        lean.setCredence(1, 0);
        lean.setEntrenchment(0, 1.0);
        lean.settleOneRound(config, null);
        check("belief supported by a held belief moves toward +1", lean.credence(1) > 0);

        Web lonely = new Web.Builder(1).build();
        Agent pushed = new Agent(lonely, config, 1);
        pushed.setCredence(0, 0);
        pushed.settleOneRound(config, new double[] {-2.0});
        check("pressure of -2 on a lone belief moves it below 0", pushed.credence(0) < 0);

        Web unlinked = new Web.Builder(2).build();
        Agent calm = new Agent(unlinked, config, 1);
        calm.setCredence(0, 0);
        calm.setCredence(1, 0);
        check("nothing to do -> settleOneRound returns 0", close(calm.settleOneRound(config, null), 0));

        boolean rejected = false;
        try {
            new Web.Builder(3).link(0, 1, 1).link(1, 0, 1);
        } catch (IllegalArgumentException e) {
            rejected = true;
        }
        check("Builder rejects the same link added twice", rejected);

        // ---------------- 2. Fast vs. reference ----------------

        SplittableRandom seeds = new SplittableRandom(7);
        int agreeDissonance = 0;
        int agreeSettle = 0;
        int trials = 100;
        for (int t = 0; t < trials; t++) {
            Web web = Web.generate(config, seeds.nextLong());
            double[][] grid = DenseReference.toGrid(web);
            Agent mind = new Agent(web, config, seeds.nextLong());

            if (Math.abs(mind.dissonance() - DenseReference.dissonance(grid, mind.credences())) < 1e-9) {
                agreeDissonance++;
            }

            // Same starting beliefs, same update order, three rounds each: must match.
            double[] copy = mind.credences();
            double[] entrench = new double[web.size()];
            java.util.Arrays.fill(entrench, config.baseEntrenchment);
            int[] order = new int[web.size()];
            for (int i = 0; i < order.length; i++) {
                order[i] = i;
            }
            for (int i = order.length - 1; i > 0; i--) {  // Fisher-Yates, as in Agent
                int j = seeds.nextInt(i + 1);
                int tmp = order[i];
                order[i] = order[j];
                order[j] = tmp;
            }
            for (int r = 0; r < 3; r++) {
                mind.settleInOrder(config, null, order);
                DenseReference.settleInOrder(grid, copy, entrench, config.openness, config, null, order);
            }
            if (maxDifference(mind.credences(), copy) < 1e-9) {
                agreeSettle++;
            }
        }
        check("sparse dissonance == dense reference (" + agreeDissonance + "/" + trials + " webs)",
                agreeDissonance == trials);
        check("sparse settling == dense reference (" + agreeSettle + "/" + trials + " webs)",
                agreeSettle == trials);

        // ---------------- 3. Behavior on generated webs ----------------

        int converged = 0;
        int calmer = 0;
        for (int t = 0; t < 200; t++) {
            Web web = Web.generate(config, seeds.nextLong());
            Agent mind = new Agent(web, config, seeds.nextLong());
            double before = mind.dissonance();
            int rounds = mind.settle(config, null);
            if (rounds > 0 && rounds < config.maxRounds) {
                converged++;
            }
            if (mind.dissonance() < before) {
                calmer++;
            }
        }
        check("settle() converges before maxRounds (" + converged + "/200)", converged == 200);
        check("settling from random beliefs lowers dissonance (" + calmer + "/200)", calmer >= 190);

        Config tidy = new Config();
        tidy.frustration = 0;
        Web tidyWeb = Web.generate(tidy, 3);
        Agent believer = new Agent(tidyWeb, tidy, 3);
        for (int i = 0; i < tidyWeb.size(); i++) {
            believer.setCredence(i, 0.9 * tidyWeb.hiddenWorldview(i));
        }
        believer.settle(tidy, null);
        check("a coherent mind stays on its worldview after settling",
                believer.matchWithHiddenWorldview() == 1.0);

        // ---------------- 4. Reproducibility ----------------

        Web shared = Web.generate(config, 99);
        Web again = Web.generate(config, 99);
        check("same seed -> identical web", shared.linkCount() == again.linkCount()
                && close(new Agent(shared, config, 5).dissonance(), new Agent(again, config, 5).dissonance()));

        Population serial = new Population(shared, config, 500, 2026);
        Population parallel = new Population(shared, config, 500, 2026);
        serial.settleAll(config, false);
        parallel.settleAll(config, true);
        check("parallel settling gives EXACTLY the same result as one core",
                serial.fingerprint() == parallel.fingerprint());

        // ---------------- Summary ----------------
        System.out.printf("%n%d passed, %d failed%n", passed, failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void check(String name, boolean ok) {
        System.out.println((ok ? "PASS  " : "FAIL  ") + name);
        if (ok) {
            passed++;
        } else {
            failed++;
        }
    }

    private static boolean close(double x, double y) {
        return Math.abs(x - y) < 1e-9;
    }

    private static double maxDifference(double[] x, double[] y) {
        double worst = 0;
        for (int i = 0; i < x.length; i++) {
            worst = Math.max(worst, Math.abs(x[i] - y[i]));
        }
        return worst;
    }
}
