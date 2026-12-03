# Web of Belief: design doc

> Why do some arguments change a whole worldview while others bounce off?
> And why do debates so rarely change anyone's mind?

This is the plan before any code. Every rule of the world is written here first,
so that when the results come out, I know exactly what caused them.

---

## 0. The idea it comes from

**Quine** (*Two Dogmas of Empiricism*, 1951; *The Web of Belief*, with Ullian, 1970):
beliefs aren't a list. They're a connected web. Experience hits the **edge** of the web.
Beliefs at the **center** (logic, deep commitments) are protected, because changing one would
force you to rewire everything around it. Faced with a challenge, we usually adjust something
at the edge instead.

Related ideas the simulation can test:
- **Lakatos**: a theory has a protected *hard core* and a *protective belt* that absorbs attacks.
- **Kuhn**: worldviews don't change gradually. Problems pile up quietly, then the whole thing
  flips at once (a *paradigm shift*).
- **Festinger**: inconsistent beliefs feel bad (*cognitive dissonance*), and people resolve it
  in whatever way is cheapest. That isn't always the true way.
- **Thagard**: belief as *coherence*. A mind settles into the most internally consistent set
  of beliefs it can reach, which is the mechanism used below.

**How this differs from most polarization models:** those are about the *space between people*
(who likes whom). This is about the *inside of one mind* (how beliefs hold each other up), and
what happens when an argument hits it.

---

## 1. The question, made precise

1. **Absorption:** how often does the rest of the web pull an attacked belief back to where
   it was?
2. **Ripple:** when a belief does change, how many *other* beliefs change with it?
3. **Strategy:** which way of arguing changes the most minds: attacking the core, chipping at
   the edges, finding common ground, or asking questions that expose inconsistency?
4. **Conversion:** do worldviews change gradually or all at once?
5. **Society:** when everyone argues with everyone, do we converge, split into a few camps,
   or stay diverse? How many stable worldviews does a given web of logic allow?

---

## 2. The world

### Propositions
A fixed set of `P` statements (default 30): "Machines can think," "Free will exists," and so on.
In the abstract version they're just `P0 … P29`.

### The web (how propositions relate)
A graph. An edge between two propositions has a weight from -1 to +1:
- **positive** = they **support** each other (believing one makes the other more plausible)
- **negative** = they're in **tension** (believing one makes the other harder to hold)
- no edge = unrelated

**Generating a web** (for the abstract experiments):
1. Build the shape with *preferential attachment*: new propositions tend to connect to
   already well-connected ones. This naturally creates a few **hub** beliefs (the core) and
   many **edge** beliefs (the periphery), which is exactly Quine's picture. No core is
   assigned by hand; it emerges.
2. Choose edge signs so that one hidden worldview (and its exact opposite) is perfectly
   coherent.
3. Flip a fraction of edges at random. This **frustration** setting controls how messy logic
   is: at 0 there are exactly two coherent worldviews; as it rises, many partial,
   compromise worldviews become possible.

**Centrality** of a belief = how connected it is (number of edges plus their strength).
High centrality = core. Low centrality = periphery.

### Agents (minds)
Each agent has:
- `credence[i]`: how strongly they believe proposition `i`, from -1 (confident it's false)
  through 0 (unsure) to +1 (confident it's true)
- `entrenchment[i]`: 0 to 1, how resistant that belief is to change
- `identity`: a few beliefs marked as part of who they are (much higher entrenchment)
- `openness`: 0 to 1, a general willingness to update
- *(later)* their own personal web, if logic isn't shared (see open decision 2)

### Dissonance (how uncomfortable a mind is)
```
dissonance = − Σ over edges (i, j) of  weight(i, j) × credence[i] × credence[j]
```
If two supporting beliefs are both held, that term is negative, which is good. If two beliefs
in tension are both held, it's positive, which hurts. **Minds try to lower their dissonance.**

*(This is the same math as the energy of a Hopfield network or a magnet in physics.
Worth knowing: it's a well-studied system, so there's theory to check the results against.)*

---

## 3. How a mind settles

After anything changes, the mind **settles**: each belief is pulled toward what its neighbors
imply, and entrenched beliefs move less.

```
repeat until nothing moves much (or 1000 rounds):
    for each belief i, in random order:
        pull    = Σ over neighbors j of weight(i, j) × credence[j]  +  outside_pressure[i]
        target  = tanh(gain × pull)                 // squashes it into −1..+1
        credence[i] += (1 − entrenchment[i]) × openness × rate × (target − credence[i])
```

~~Dissonance should never go up while settling.~~ **Wrong, found during M1.** Across 2,000
minds, dissonance rose in about 8% of settling rounds (always by small amounts). The reason:
a belief held confidently but only weakly supported *relaxes toward doubt*, and giving up
that confidence costs a little "comfort." So the mind isn't purely minimizing dissonance.
It's also refusing to stay certain without good reason. Overall, settling from random
beliefs lowers dissonance in every case tested, and every mind settles (slowest: 451 rounds).

Also seen in M1: different starting beliefs can settle into **different stable worldviews**,
and some are less coherent than others, but the mind can't leave them. That's E5 appearing early.

---

## 4. One argument

Arguer A tries to move listener L's belief `t` toward value `d` (+1 or −1), with strength `s`.

```
1. IN THE ROOM:      apply outside_pressure[t] = s × d × trust(L→A), then settle.
                     Record how L's beliefs look now.
2. THE NEXT MORNING: remove the pressure (the arguer is gone), then settle again.
                     Record what *survived*.
3. Compare before / in the room / next morning.
```

The "next morning" step is the interesting part. Real people often concede in the moment and
quietly revert later. The web pulls them back.

**Outcomes, per argument:**

| Outcome | Meaning |
|---|---|
| **Absorbed** | belief `t` is back near where it started by the next morning, and nothing else changed |
| **Deflected** *(added in M2)* | belief `t` survived, but other beliefs changed to protect it (Lakatos's protective belt) |
| **Moved** | `t` changed and stayed changed, with few other beliefs affected |
| **Ripple** | `t` changed and pulled ≥ 3 other beliefs with it |
| **Conversion** | ≥ 25% of all beliefs flipped sign at once |
| **Backfire** *(optional)* | `t` ended *further* from `d` than it started |

---

## 5. Argument strategies (the experiment)

All implement one Java interface:

```java
interface Strategy {
    Argument choose(Agent arguer, Agent listener, Web web);
}
```

| Strategy | Which belief it targets | Real-world analogue |
|---|---|---|
| `RandomTopic` | a random belief they disagree on | **Baseline** |
| `CoreAttack` | the listener's most *central* belief they disagree on | going straight for the big one |
| `PeripheryFirst` | the listener's least central disagreement | chipping at the edges |
| `CommonGround` | first reinforces beliefs they *share* (building trust), then argues the nearest disagreement | diplomacy, MUN |
| `Socratic` | doesn't push the arguer's view at all. Finds the listener's belief under the *most internal tension* (highest local dissonance) and nudges it toward whatever the listener's *own* web implies | asking questions |

`Socratic` is the one closest to my own habit: asking questions instead of making claims.
If it wins, that's the post.

---

## 6. What gets measured

| Metric | What it captures |
|---|---|
| **Absorption rate** | % of arguments undone by the next morning |
| **Ripple size** | number of non-target beliefs that changed by > 0.3 |
| **Mind change** | total distance the listener's beliefs moved (next-morning vs. before) |
| **Concede-then-revert gap** | how far the listener moved in the room minus how far they stayed moved |
| **Dissonance before / after** | did the argument leave the mind more or less coherent? |
| **Conversions** | count, plus dissonance in the 10 arguments *before* each one (do problems pile up first, as Kuhn predicts?) |
| **Worldview count** *(population)* | how many distinct clusters of agents exist |
| **Polarization** *(population)* | how far apart the clusters are |

Output: CSV per experiment. Analysis and charts in R.

---

## 7. Experiments

Write down a prediction **before** running each one.

| # | Experiment | Vary | My prediction (fill in first!) |
|---|---|---|---|
| E1 | Which strategy changes the most minds? | strategy | |
| E2 | Is "debates don't work" just entrenchment? | average entrenchment | |
| E3 | Are conversions sudden, after pressure builds? | track over many arguments | |
| E4 | Are tightly connected minds harder to persuade? | web density (edges per belief) | |
| E5 | Does a society converge, split, or stay diverse? | frustration, debate partner choice | |
| E6 | When does backfire happen, if ever? | identity beliefs on/off, reactance | |

Each single-mind experiment: one arguer × 1,000 freshly generated listeners × 20 seeds.

---

## 8. Defaults

| Parameter | Default | |
|---|---|---|
| propositions `P` | 30 | |
| edges per new belief | 2 | gives an average degree of about 4 |
| frustration | 0.1 | 10% of edges flipped |
| `gain` | 2.0 | how decisively beliefs follow their neighbors |
| `rate` | 0.3 | settling speed |
| settle tolerance | 0.001 | stop when no belief moves more than this |
| max settle rounds | 1000 | |
| argument strength `s` | 1.0 | |
| base entrenchment | 0.2 | |
| identity entrenchment | 0.8 | |
| identity beliefs per agent | 3 | |
| agents (population runs) | 200 | |
| debates per step | 100 random pairs | |

All of these live in one `Config` class.

---

## 8.5 Performance (a first-class goal)

Java was chosen for speed, so speed is designed in, not bolted on:

- **Sparse storage:** the web is stored as compressed sparse rows (CSR), with work
  proportional to links, not beliefs².
- **Flat arrays, no boxing, no allocation** in hot loops.
- **Parallel minds:** every mind owns its own random generator, so whole populations
  settle on all cores with bit-for-bit reproducible results.
- **Verified:** fast code is checked against a slow, obviously-correct reference
  (`DenseReference`), and `./bench.sh` measures every change.

**M1 measurements** (Apple M3, 8 cores):
- one settling round on a 10,000-belief web: 0.16 ms (vs. 69 ms for the grid version,
  **434× faster**), and 0.5 MB (vs. 800 MB)
- 100,000-belief webs work (2 ms per round); the grid version would need 80 GB
- **10,000 minds × 1,000 beliefs settle completely in 9 s** on all cores
  (44 s on one), at about 200 million belief updates per second

**Scale target for population experiments:** 10,000 minds per configuration, so
20 seeds × 5 strategies is about 15 minutes, not days.

---

## 9. Code layout

```
web-of-belief/
  DESIGN.md                   ← this file
  CLAUDE.md                   ← working rules for AI assistants on this repo
  LEARN-M1.md                 ← code walkthrough + exercises, one per milestone
  check.sh / run.sh / bench.sh
  src/
    Main.java                 ← milestone demo
    Checks.java               ← self-checks (known answers, fast vs. reference, reproducibility)
    Benchmark.java            ← speed tests
    DenseReference.java       ← slow, obviously-correct version for checking
    Config.java
    Web.java                  ← CSR storage; generate(); Builder for hand-made webs
    Agent.java                ← credences, entrenchment; settle(); dissonance()
    Argument.java             ← target, direction, strength (a Java record)
    Debate.java               ← in-the-room / next-morning procedure; returns an outcome
    Outcome.java              ← enum: ABSORBED, DEFLECTED, MOVED, RIPPLE, CONVERSION, BACKFIRE
    DebateReport.java         ← before / in room / morning snapshots (a record)
    M1Demo.java, Main.java    ← milestone demos (Main = latest)
    M2Experiment.java         ← strength × target sweep → results/m2_strength_sweep.csv
    Population.java           ← many agents debating over time
    Metrics.java
    strategies/
      Strategy.java           ← the interface
      RandomTopic.java
      CoreAttack.java
      PeripheryFirst.java
      CommonGround.java
      Socratic.java
  data/
    philosophy_of_mind.csv    ← hand-built web of real propositions (M7)
  test/                       ← JUnit: settling never raises dissonance; a coherent mind doesn't move
  analysis/
    plots.R
  results/
```

---

## 10. Build milestones

Each one runs and does something visible before moving on.

- [x] **M1: One mind settles, fast.** CSR web, Agent, parallel Population, reference
      checks, benchmarks. See `LEARN-M1.md`.
      *Learn: sparse vs. dense graphs, prefix sums, Fisher-Yates, loops until
      convergence, reproducible parallelism, reference testing, honest benchmarking.*
- [x] **M2: One argument.** In the room / next morning, six outcomes (DEFLECTED added after
      the model showed the protective belt), strength × target sweep with a strength-0
      control, CSV + R chart. See `LEARN-M2.md`.
      *Learn: records, enums, switch expressions, deep vs. shallow copy, paired designs,
      deterministic parallel totals, controls.*
- [ ] **M3: Strategies.** Strategy interface plus RandomTopic, CoreAttack and PeripheryFirst.
      1,000 listeners each. Run E1. **First real result.**
      *Learn: interfaces, sorting by centrality, CSV output, R.*
- [ ] **M4: Socratic and CommonGround.** Finish E1. Add identity beliefs. Run E2 and E4.
- [ ] **M5: Conversions over time.** Repeated arguments on one mind; detect flips. Run E3.
- [ ] **M6: A society.** Population debating over many steps; count worldview clusters. Run E5.
      *Learn: clustering, parallel runs across seeds.*
- [ ] **M7: A real web.** Load a hand-written web of ~25 real philosophy-of-mind propositions
      ("The Chinese Room argument is sound," "Behavior is evidence of mind,"
      "Consciousness requires biology"…) with links I choose. Run the strategies on it.
      *Learn: reading files, parsing.*
- [ ] **M8: Stretch.** An interactive page on my website: see your own web, pick a belief to
      argue against, watch the ripple spread. *(Possible link to the questions page.)*

---

## 11. Open decisions

1. **Abstract webs, a real hand-built web, or both?** (Abstract for the science, real for the
   showcase is the current plan.)
2. **Shared or personal logic?** Does everyone agree that A supports B, or do people wire their
   beliefs differently? Personal webs are more realistic and allow "same facts, different
   webs" experiments, but they add complexity. Probably later.
3. **Does entrenchment grow with time held?** (Beliefs you've held for years get harder to move.)
4. **Backfire.** Research on the "backfire effect" is mixed; large replications found it rare.
   Include it as an optional switch and test *when* it appears, rather than assuming it.
5. **Trust.** Should trust in the arguer change after each debate? Keep it minimal so the focus
   stays inside the mind.
6. **Predictions for E1–E6.** Write them in section 7 before running anything.

---

## 12. Reading to do alongside

- Quine & Ullian, *The Web of Belief* (short)
- Quine, "Two Dogmas of Empiricism," section 6
- Kuhn, *The Structure of Scientific Revolutions*
- Lakatos, "Falsification and the Methodology of Scientific Research Programmes"
- Thagard, *Coherence in Thought and Action*
- Festinger, *A Theory of Cognitive Dissonance*

Each one is also a possible book review or notes entry.
