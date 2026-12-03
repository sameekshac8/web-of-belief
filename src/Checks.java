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

        // ---------------- 5. M2: copies and debates ----------------

        Agent original = new Agent(shared, config, 11);
        original.settle(config, null);
        double originalFirst = original.credence(0);
        Agent copy = original.copy(12);
        copy.setCredence(0, -originalFirst);
        Debate.argue(copy, new Argument(1, 1, 3), config);
        check("copy() is deep: changing and arguing with the copy leaves the original alone",
                original.credence(0) == originalFirst);

        boolean badDirection = false;
        try {
            new Argument(0, 0, 1);
        } catch (IllegalArgumentException e) {
            badDirection = true;
        }
        check("Argument rejects a direction that isn't +1 or -1", badDirection);

        // A lone belief has no web to hold it: the push moves it, then it relaxes back.
        Agent alone = new Agent(new Web.Builder(1).build(), config, 1);
        alone.setCredence(0, 0);
        DebateReport lone = Debate.argue(alone, new Argument(0, 1, 2), config);
        check("lone belief: moves in the room...", lone.targetShiftInRoom() > 0.5);
        check("...and is ABSORBED by morning (nothing holds the new view)",
                lone.outcome() == Outcome.ABSORBED);

        // A fully entrenched target never moves at all.
        Agent stubborn = new Agent(chain, config, 1);
        stubborn.setCredence(0, 0.9);
        stubborn.setCredence(1, 0.9);
        stubborn.setEntrenchment(0, 1.0);
        DebateReport frozenReport = Debate.argue(stubborn, new Argument(0, -1, 4), config);
        check("entrenched target -> ABSORBED with zero movement",
                frozenReport.outcome() == Outcome.ABSORBED && close(frozenReport.targetShiftInRoom(), 0));

        // The web pulls it back: target supported by an immovable belief.
        Agent anchored = new Agent(chain, config, 1);
        anchored.setCredence(0, 1);
        anchored.setEntrenchment(0, 1.0);
        anchored.setCredence(1, 0.9);
        anchored.settle(config, null);
        DebateReport pulledBack = Debate.argue(anchored, new Argument(1, -1, 1), config);
        check("target anchored by an immovable supporter: moves in room, ABSORBED by morning",
                pulledBack.targetShiftInRoom() > 0.3 && pulledBack.outcome() == Outcome.ABSORBED);

        // A free pair of mutual supporters, among 8 unrelated beliefs: both flip and
        // hold each other up. 2 of 10 flipped is under 25%, so it's MOVED, not CONVERSION.
        Web pairOfTen = new Web.Builder(10).link(0, 1, 1).build();
        Agent pairMind = new Agent(pairOfTen, config, 1);
        for (int i = 0; i < 10; i++) {
            pairMind.setCredence(i, 0);
        }
        pairMind.setCredence(0, 0.9);
        pairMind.setCredence(1, 0.9);
        pairMind.settle(config, null);
        DebateReport pairReport = Debate.argue(pairMind, new Argument(0, -1, 4), config);
        check("mutually supporting pair flips together and stays -> MOVED",
                pairReport.outcome() == Outcome.MOVED && pairReport.morning()[1] < 0);

        // A clique of 4 mutual supporters PROTECTS an attacked member: even a huge push
        // flips only the target in the room, and the other three pull it back by morning.
        // (Originally expected CONVERSION here. The model disagreed, and the model was right.)
        Web clique = new Web.Builder(4).link(0, 1, 1).link(0, 2, 1).link(0, 3, 1)
                .link(1, 2, 1).link(1, 3, 1).link(2, 3, 1).build();
        Agent cliqueMind = new Agent(clique, config, 1);
        for (int i = 0; i < 4; i++) {
            cliqueMind.setCredence(i, 0.9);
        }
        cliqueMind.settle(config, null);
        DebateReport cliqueReport = Debate.argue(cliqueMind, new Argument(0, -1, 8), config);
        check("tight clique shields its attacked member -> ABSORBED even at strength 8",
                cliqueReport.outcome() == Outcome.ABSORBED && cliqueReport.inRoom()[0] < 0);

        // A star: one hub, three beliefs that rest ONLY on it. Topple the hub, and
        // everything resting on it falls too, and stays fallen.
        Web star = new Web.Builder(4).link(0, 1, 1).link(0, 2, 1).link(0, 3, 1).build();
        Agent starMind = new Agent(star, config, 1);
        for (int i = 0; i < 4; i++) {
            starMind.setCredence(i, 0.9);
        }
        starMind.settle(config, null);
        DebateReport starReport = Debate.argue(starMind, new Argument(0, -1, 8), config);
        check("toppling the hub of a star -> CONVERSION (" + starReport.outcome() + ")",
                starReport.outcome() == Outcome.CONVERSION);

        // classify() checks in the right order.
        check("classify: many flips wins over everything -> CONVERSION",
                Debate.classify(1, 10, 10, 30, config) == Outcome.CONVERSION);
        check("classify: moved away from the argument -> BACKFIRE",
                Debate.classify(-0.5, 0, 0, 30, config) == Outcome.BACKFIRE);
        check("classify: barely moved, nothing else changed -> ABSORBED",
                Debate.classify(0.1, 0, 0, 30, config) == Outcome.ABSORBED);
        check("classify: target held but others changed -> DEFLECTED",
                Debate.classify(0.1, 2, 2, 30, config) == Outcome.DEFLECTED);
        check("classify: moved with 3 others -> RIPPLE",
                Debate.classify(0.5, 3, 0, 30, config) == Outcome.RIPPLE);
        check("classify: moved alone -> MOVED",
                Debate.classify(0.5, 1, 0, 30, config) == Outcome.MOVED);

        // The experiment gives identical numbers on one core and on all of them.
        var serialRun = M2Experiment.run(config, 2, 100, new double[] {1, 4}, false);
        var parallelRun = M2Experiment.run(config, 2, 100, new double[] {1, 4}, true);
        boolean same = true;
        for (int k = 0; k < serialRun.size(); k++) {
            same &= java.util.Arrays.equals(serialRun.get(k).outcomeCounts(), parallelRun.get(k).outcomeCounts())
                    && serialRun.get(k).meanRevertGap() == parallelRun.get(k).meanRevertGap();
        }
        check("M2 experiment: parallel == serial, exactly", same);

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
