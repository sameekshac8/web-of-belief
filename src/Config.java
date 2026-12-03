/**
 * Every parameter of the simulation, in one place.
 *
 * Rule: no "magic numbers" anywhere else in the code. If a number affects the
 * results, it lives here, so an experiment is just "change a field, run again".
 */
public class Config {

    // ----- The web (how propositions relate) -----

    /** How many propositions exist. */
    public int propositions = 30;

    /** Each new belief added to the web links to this many existing beliefs. */
    public int edgesPerNewBelief = 2;

    /** Fraction of links whose sign is flipped at random. 0 = perfectly tidy logic. */
    public double frustration = 0.1;

    /** Link strengths are drawn uniformly between these two values. */
    public double minEdgeStrength = 0.3;
    public double maxEdgeStrength = 1.0;

    // ----- Settling (how a mind makes itself consistent) -----

    /** How decisively a belief follows its neighbors. Higher = more black-and-white. */
    public double gain = 2.0;

    /** How far a belief moves toward its target in one update (0 to 1). */
    public double rate = 0.3;

    /** Settling stops when no belief moves more than this in a full round. */
    public double tolerance = 0.001;

    /** Settling gives up after this many rounds, even if still moving. */
    public int maxRounds = 1000;

    // ----- Agents -----

    /** Default resistance of every belief to change (0 = fluid, 1 = frozen). */
    public double baseEntrenchment = 0.2;

    /** General willingness to update (0 = never, 1 = fully). */
    public double openness = 1.0;

    // ----- Arguments and debates -----

    /** How hard an argument pushes on its target belief. */
    public double argumentStrength = 1.0;

    /** A belief counts as "changed" if it moved more than this (on the -1..+1 scale). */
    public double changeThreshold = 0.3;

    /** A RIPPLE needs at least this many OTHER beliefs to change. */
    public int rippleMinimum = 3;

    /** A CONVERSION needs at least this fraction of all beliefs to flip sign. */
    public double conversionFraction = 0.25;

    // ----- Reproducibility -----

    /** Same seed = exactly the same run, every time. */
    public long seed = 42;
}
