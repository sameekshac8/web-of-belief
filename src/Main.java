/**
 * Milestone 2 demo: one mind, one argument, told as a story.
 *
 * The same settled mind (a fresh copy each time) hears three arguments:
 *   1. against its most central belief, at normal strength
 *   2. against its least central belief, at normal strength
 *   3. against its most central belief, 10x harder
 *
 * Run with:  ./run.sh            (the full experiment: ./run.sh M2Experiment)
 */
public class Main {

    public static void main(String[] args) {
        Config config = new Config();
        Web web = Web.generate(config, config.seed);
        Agent mind = new Agent(web, config, Population.seedFor(config.seed, 1));
        mind.settle(config, null);

        Integer[] byCentrality = web.beliefsByCentrality();
        int core = byCentrality[0];
        int periphery = byCentrality[byCentrality.length - 1];

        System.out.printf("A settled mind: %d beliefs. Dissonance %.2f.%n",
                web.size(), mind.dissonance());
        System.out.printf("Most central belief: P%d (centrality %.2f). Least central: P%d (%.2f).%n",
                core, web.centrality(core), periphery, web.centrality(periphery));

        tell("1. Against the CORE, normal strength", mind.copy(101),
                Argument.against(mind, core, config.argumentStrength), web, config);
        tell("2. Against the PERIPHERY, normal strength", mind.copy(102),
                Argument.against(mind, periphery, config.argumentStrength), web, config);
        tell("3. Against the CORE, 10x strength", mind.copy(103),
                Argument.against(mind, core, 10 * config.argumentStrength), web, config);
    }

    private static void tell(String title, Agent listener, Argument argument, Web web, Config config) {
        DebateReport r = Debate.argue(listener, argument, config);
        int t = argument.target();

        System.out.printf("%n=== %s ===%n", title);
        System.out.printf("Arguing that P%d is %s (strength %.1f)%n",
                t, argument.direction() > 0 ? "TRUE" : "FALSE", argument.strength());
        System.out.printf("%8s %10s | %7s %8s %8s%n", "belief", "centrality", "before", "in room", "morning");

        for (int i = 0; i < r.before().length; i++) {
            boolean moved = Math.abs(r.inRoom()[i] - r.before()[i]) > 0.1
                    || Math.abs(r.morning()[i] - r.before()[i]) > 0.1;
            if (i == t || moved) {
                System.out.printf("%8s %10.2f | %+7.2f %+8.2f %+8.2f%s%n",
                        "P" + i, web.centrality(i), r.before()[i], r.inRoom()[i], r.morning()[i],
                        i == t ? "   <- target" : "");
            }
        }

        System.out.printf("Dissonance: %.2f before, %.2f in the room, %.2f next morning%n",
                r.dissonanceBefore(), r.dissonanceInRoom(), r.dissonanceMorning());
        System.out.printf("Target moved %+.2f in the room, %+.2f by morning (lost overnight: %.2f)%n",
                r.targetShiftInRoom(), r.targetShiftMorning(), r.revertGap());
        System.out.printf("Other beliefs changed: %d. Beliefs flipped: %d.%n", r.rippleSize(), r.flipped());
        System.out.printf("OUTCOME: %s (%s)%n", r.outcome(), r.outcome().meaning());
    }
}
