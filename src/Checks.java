import java.util.Random;

/**
 * Self-checks for Milestone 1. Run with:  ./check.sh
 *
 * Each check builds a tiny situation where we KNOW the right answer, then asks the
 * code. If your dissonance(), settleOneRound() and settle() are right, everything passes.
 *
 * (Later we'll switch to JUnit, the standard Java testing tool. This is the same idea
 * with no setup.)
 */
public class Checks {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        Config config = new Config();

        // ---- dissonance() ----

        // Two beliefs that support each other, both fully believed: comfortable.
        Web pair = new Web(2);
        pair.setWeight(0, 1, 0.5);
        Agent a = new Agent(pair, config, new Random(1));
        a.setCredence(0, 1);
        a.setCredence(1, 1);
        check("supporting beliefs both held -> dissonance -0.5", close(a.dissonance(), -0.5));

        // Same two beliefs, but one rejected: uncomfortable.
        a.setCredence(1, -1);
        check("supporting beliefs, one rejected -> dissonance +0.5", close(a.dissonance(), 0.5));

        // Two beliefs in tension, both believed: uncomfortable.
        Web tense = new Web(2);
        tense.setWeight(0, 1, -0.8);
        Agent b = new Agent(tense, config, new Random(1));
        b.setCredence(0, 1);
        b.setCredence(1, 1);
        check("beliefs in tension both held -> dissonance +0.8", close(b.dissonance(), 0.8));

        // Each pair must be counted ONCE, not twice (a common bug).
        Web triangle = new Web(3);
        triangle.setWeight(0, 1, 1);
        triangle.setWeight(1, 2, 1);
        triangle.setWeight(0, 2, 1);
        Agent c = new Agent(triangle, config, new Random(1));
        for (int i = 0; i < 3; i++) {
            c.setCredence(i, 1);
        }
        check("triangle of support, all held -> dissonance -3 (each link counted once)",
                close(c.dissonance(), -3));

        // ---- settleOneRound() ----

        // A fully entrenched belief never moves.
        Web frozenWeb = new Web(2);
        frozenWeb.setWeight(0, 1, 1);
        Agent frozen = new Agent(frozenWeb, config, new Random(1));
        frozen.setCredence(0, 0.7);
        frozen.setCredence(1, -0.9);
        frozen.setEntrenchment(0, 1.0);
        frozen.settleOneRound(config, new Random(1), null);
        check("entrenchment 1.0 -> belief doesn't move", close(frozen.credence(0), 0.7));
        check("...but its un-entrenched neighbor does", !close(frozen.credence(1), -0.9));

        // A supported belief moves TOWARD its supporter.
        Web leanWeb = new Web(2);
        leanWeb.setWeight(0, 1, 1);
        Agent lean = new Agent(leanWeb, config, new Random(1));
        lean.setCredence(0, 1);
        lean.setCredence(1, 0);
        lean.setEntrenchment(0, 1.0);
        lean.settleOneRound(config, new Random(1), null);
        check("belief supported by a held belief moves toward +1", lean.credence(1) > 0);

        // Pressure pushes a belief even with no links at all.
        Web lonely = new Web(1);
        Agent pushed = new Agent(lonely, config, new Random(1));
        pushed.setCredence(0, 0);
        pushed.settleOneRound(config, new Random(1), new double[] {-2.0});
        check("pressure of -2 on a lone belief moves it below 0", pushed.credence(0) < 0);

        // The return value is the biggest single change.
        Web still = new Web(2);
        Agent calm = new Agent(still, config, new Random(1));
        calm.setCredence(0, 0);
        calm.setCredence(1, 0);
        double change = calm.settleOneRound(config, new Random(1), null);
        check("nothing to do -> settleOneRound returns 0", close(change, 0));

        // ---- settle() on real generated webs ----

        Random rng = new Random(7);
        int converged = 0;
        int calmer = 0;
        int trials = 200;
        for (int t = 0; t < trials; t++) {
            Web web = Web.generate(config, rng);
            Agent mind = new Agent(web, config, rng);
            double before = mind.dissonance();
            int rounds = mind.settle(config, rng, null);
            if (rounds > 0 && rounds < config.maxRounds) {
                converged++;
            }
            if (mind.dissonance() < before) {
                calmer++;
            }
        }
        check("settle() converges before maxRounds (" + converged + "/" + trials + ")",
                converged == trials);
        check("settling from random beliefs lowers dissonance (" + calmer + "/" + trials + ")",
                calmer >= trials * 0.95);

        // A mind that already holds the hidden worldview of a tidy web barely moves.
        Config tidy = new Config();
        tidy.frustration = 0;
        Web tidyWeb = Web.generate(tidy, new Random(3));
        Agent believer = new Agent(tidyWeb, tidy, new Random(3));
        for (int i = 0; i < tidyWeb.size(); i++) {
            believer.setCredence(i, 0.9 * tidyWeb.hiddenWorldview(i));
        }
        believer.settle(tidy, new Random(3), null);
        check("a coherent mind stays on its worldview after settling",
                believer.matchWith(tidyWeb) == 1.0);

        // ---- summary ----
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
}
