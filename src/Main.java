import java.util.Random;

/**
 * Milestone 1: build one web, drop a few random minds into it, and watch them settle.
 *
 * Run it with:  ./run.sh
 */
public class Main {

    public static void main(String[] args) {
        Config config = new Config();
        Random rng = new Random(config.seed);

        Web web = Web.generate(config, rng);
        describeWeb(web);

        for (int mind = 1; mind <= 3; mind++) {
            Agent agent = new Agent(web, config, rng);
            watchSettle(mind, agent, web, config, rng);
        }
    }

    private static void describeWeb(Web web) {
        System.out.println("=== The web ===");
        System.out.printf("%d beliefs, %d links (%d of them tensions)%n",
                web.size(), web.linkCount(), web.tensionCount());

        Integer[] order = web.beliefsByCentrality();
        System.out.print("Core (most central): ");
        for (int k = 0; k < 5; k++) {
            System.out.printf("P%d (%.2f)  ", order[k], web.centrality(order[k]));
        }
        System.out.println();
        System.out.print("Periphery (least central): ");
        for (int k = web.size() - 5; k < web.size(); k++) {
            System.out.printf("P%d (%.2f)  ", order[k], web.centrality(order[k]));
        }
        System.out.println();
    }

    private static void watchSettle(int mind, Agent agent, Web web, Config config, Random rng) {
        System.out.printf("%n=== Mind #%d ===%n", mind);
        double start = agent.dissonance();
        System.out.printf("round   0   dissonance %7.3f   (random starting beliefs)%n", start);

        int round = 0;
        double biggestChange;
        do {
            biggestChange = agent.settleOneRound(config, rng, null);
            round++;
            if (round <= 10 || round % 10 == 0) {
                System.out.printf("round %3d   dissonance %7.3f   biggest move %.4f%n",
                        round, agent.dissonance(), biggestChange);
            }
        } while (biggestChange >= config.tolerance && round < config.maxRounds);

        System.out.printf("Settled after %d rounds. Dissonance %.3f -> %.3f%n",
                round, start, agent.dissonance());
        System.out.printf("Matches the web's hidden worldview on %.0f%% of beliefs%n",
                100 * agent.matchWith(web));
    }
}
