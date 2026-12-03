import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

/**
 * M2 experiment: how do argument STRENGTH and TARGET (core vs. periphery) change what
 * an argument does to a mind?
 *
 * Design: "paired". Every condition is tried on exactly the same settled minds (each
 * gets a fresh deep copy), so differences between conditions come from the argument,
 * not from luck in which minds were drawn.
 *
 * Run with:  ./run.sh M2Experiment     (writes results/m2_strength_sweep.csv)
 */
public final class M2Experiment {

    enum Target { CORE, PERIPHERY, RANDOM }

    record Condition(Target target, double strength) {}

    /** Totals for one condition across every web and every mind. */
    record Summary(Condition condition, int n, int[] outcomeCounts,
                   double meanRipple, double meanShiftInRoom,
                   double meanShiftMorning, double meanRevertGap) {

        double fraction(Outcome o) {
            return (double) outcomeCounts[o.ordinal()] / n;
        }
    }

    static final double[] STRENGTHS = {0, 0.25, 0.5, 1, 2, 4, 8, 16};  // 0 = control: must change nothing

    public static void main(String[] args) throws IOException {
        Config config = new Config();
        int webs = 20;
        int mindsPerWeb = 500;

        long t = System.nanoTime();
        List<Summary> results = run(config, webs, mindsPerWeb, STRENGTHS, true);
        double seconds = (System.nanoTime() - t) / 1e9;

        printTable(results);
        Path csv = Path.of("results", "m2_strength_sweep.csv");
        writeCsv(results, csv);
        int debates = results.size() * webs * mindsPerWeb;
        System.out.printf("%n%,d debates in %.1f s. Saved %s%n", debates, seconds, csv);
    }

    /** Runs every condition on the same minds. Deterministic: parallel == serial. */
    static List<Summary> run(Config config, int webs, int mindsPerWeb, double[] strengths,
                             boolean parallel) {
        List<Condition> conditions = new ArrayList<>();
        for (Target target : Target.values()) {
            for (double s : strengths) {
                conditions.add(new Condition(target, s));
            }
        }

        int c = conditions.size();
        long[][] counts = new long[c][Outcome.values().length];
        double[] rippleSum = new double[c];
        double[] inRoomSum = new double[c];
        double[] morningSum = new double[c];
        double[] gapSum = new double[c];

        for (int w = 0; w < webs; w++) {
            Web web = Web.generate(config, Population.seedFor(config.seed, w));
            Population minds = new Population(web, config, mindsPerWeb,
                    Population.seedFor(config.seed + 1, w));
            minds.settleAll(config, parallel);

            Integer[] byCentrality = web.beliefsByCentrality();
            int core = byCentrality[0];
            int periphery = byCentrality[byCentrality.length - 1];

            for (int ci = 0; ci < c; ci++) {
                Condition cond = conditions.get(ci);
                long conditionSeed = Population.seedFor(config.seed + 2, w * 1000 + ci);

                // Each mind writes only its own slot in these arrays, so the parallel loop
                // is safe. Totals are added up afterwards, in one thread, in a fixed order,
                // which keeps the sums bit-for-bit identical however the threads ran.
                int[] outcome = new int[mindsPerWeb];
                double[] ripple = new double[mindsPerWeb];
                double[] inRoom = new double[mindsPerWeb];
                double[] morning = new double[mindsPerWeb];
                double[] gap = new double[mindsPerWeb];

                IntStream indices = IntStream.range(0, mindsPerWeb);
                if (parallel) {
                    indices = indices.parallel();
                }
                indices.forEach(i -> {
                    long seed = Population.seedFor(conditionSeed, i);
                    Agent listener = minds.mind(i).copy(seed);
                    int target = switch (cond.target()) {
                        case CORE -> core;
                        case PERIPHERY -> periphery;
                        case RANDOM -> new SplittableRandom(seed).nextInt(web.size());
                    };
                    Argument argument = Argument.against(listener, target, cond.strength());
                    DebateReport report = Debate.argue(listener, argument, config);
                    outcome[i] = report.outcome().ordinal();
                    ripple[i] = report.rippleSize();
                    inRoom[i] = report.targetShiftInRoom();
                    morning[i] = report.targetShiftMorning();
                    gap[i] = report.revertGap();
                });

                for (int i = 0; i < mindsPerWeb; i++) {
                    counts[ci][outcome[i]]++;
                    rippleSum[ci] += ripple[i];
                    inRoomSum[ci] += inRoom[i];
                    morningSum[ci] += morning[i];
                    gapSum[ci] += gap[i];
                }
            }
        }

        int n = webs * mindsPerWeb;
        List<Summary> results = new ArrayList<>();
        for (int ci = 0; ci < c; ci++) {
            int[] outcomeCounts = new int[Outcome.values().length];
            for (int o = 0; o < outcomeCounts.length; o++) {
                outcomeCounts[o] = (int) counts[ci][o];
            }
            results.add(new Summary(conditions.get(ci), n, outcomeCounts,
                    rippleSum[ci] / n, inRoomSum[ci] / n, morningSum[ci] / n, gapSum[ci] / n));
        }
        return results;
    }

    /**
     * Prints every outcome as a column by looping over Outcome.values(), so adding a new
     * outcome to the enum automatically adds a column here. (The first version listed
     * them by hand, and adding DEFLECTED silently left it out. Lesson learned.)
     */
    static void printTable(List<Summary> results) {
        StringBuilder header = new StringBuilder(String.format("%-10s %8s |", "target", "strength"));
        for (Outcome o : Outcome.values()) {
            header.append(String.format(" %10s", o.name().toLowerCase()));
        }
        header.append(String.format(" | %7s %8s %8s %6s", "ripple#", "in room", "morning", "gap"));
        System.out.println(header);

        for (Summary s : results) {
            StringBuilder row = new StringBuilder(String.format("%-10s %8.2f |",
                    s.condition().target(), s.condition().strength()));
            for (Outcome o : Outcome.values()) {
                row.append(String.format(" %9.1f%%", 100 * s.fraction(o)));
            }
            row.append(String.format(" | %7.2f %8.2f %8.2f %6.2f",
                    s.meanRipple(), s.meanShiftInRoom(), s.meanShiftMorning(), s.meanRevertGap()));
            System.out.println(row);
        }
    }

    /**
     * Writes one row per condition. Locale.ROOT forces "0.25", not "0,25": in some
     * countries' settings Java would write a decimal comma, and the CSV would break.
     * try-with-resources closes the file even if something throws halfway through.
     */
    static void writeCsv(List<Summary> results, Path path) throws IOException {
        Files.createDirectories(path.getParent());
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(path))) {
            StringBuilder header = new StringBuilder("target,strength,n");
            for (Outcome o : Outcome.values()) {
                header.append(',').append(o.name().toLowerCase());
            }
            header.append(",mean_ripple,mean_shift_in_room,mean_shift_morning,mean_revert_gap");
            out.println(header);

            for (Summary s : results) {
                StringBuilder row = new StringBuilder(String.format(Locale.ROOT, "%s,%.2f,%d",
                        s.condition().target(), s.condition().strength(), s.n()));
                for (Outcome o : Outcome.values()) {
                    row.append(String.format(Locale.ROOT, ",%.4f", s.fraction(o)));
                }
                row.append(String.format(Locale.ROOT, ",%.4f,%.4f,%.4f,%.4f",
                        s.meanRipple(), s.meanShiftInRoom(), s.meanShiftMorning(), s.meanRevertGap()));
                out.println(row);
            }
        }
    }
}
