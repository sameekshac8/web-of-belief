# Learn M2: one argument

What we built: an argument that pushes on one belief "in the room," a mind that settles
again "the next morning," six named outcomes, and an experiment that runs 240,000 debates
in about 2 seconds.

**Read in this order:** `Argument` → `Outcome` → `DebateReport` → `Debate` →
`Agent.copy` → `Main` (the story demo) → `M2Experiment` → `analysis/m2_plot.R`.

```
./run.sh                  # the story: one mind, three arguments
./run.sh M2Experiment     # the experiment → results/m2_strength_sweep.csv
Rscript analysis/m2_plot.R  # the chart → results/m2_outcomes.png
./run.sh M1Demo           # the old M1 demo still works
```

---

## 1. What happened while building it

Three moments where the model knew better than I did. They're worth more than the code.

1. **A test I wrote was wrong.** I expected a 4-belief clique (all supporting each other),
   argued hard enough, to convert completely. It didn't. The attacked belief flipped in
   the room, but the other three kept holding each other up and pulled it back by morning.
   A tightly knit cluster protects its members. I rewrote the test to assert what the
   model actually, correctly does, and added a "star" test, where knocking out a hub
   *does* topple everything resting on it.
2. **The outcome labels were missing a case.** At 10× strength against the core, the core
   belief survived, but three *other* beliefs flipped for good, and the mind ended up
   *more* coherent than before. The original labels called that ABSORBED ("nothing
   lasting changed"), which was false. That's Lakatos's *protective belt*: sacrifice
   auxiliary beliefs to save the core. So there's now a sixth outcome, **DEFLECTED**.
   (Your call as the researcher: keep it, rename it, redefine it.)
3. **A suspicious number got a control.** Feather-light arguments (strength 0.25) sometimes
   caused ripples. A bug? I added a **strength-0 control**: an argument that pushes with
   zero force must change nothing. It changed nothing (100% ABSORBED), and every mind had
   fully settled. So the effect is real: a few minds sit right on a tipping point. The
   control now runs in every sweep.

The general lesson: **when the model surprises you, find out whether you're wrong or
it is.** Sometimes it's a bug. Often it's the finding.

---

## 2. Concept by concept

### 2.1 Records (`Argument`, `DebateReport`)
```java
public record Argument(int target, int direction, double strength) { ... }
```
One line gives you a constructor, getters (`argument.target()`), `equals`, `hashCode` and
`toString`. Use a record when a class exists to *carry values*, not to *do things*.
They're immutable: no setters, and the fields are final.

**Compact constructor:** validation that runs on every creation:
```java
public Argument {
    if (direction != 1 && direction != -1) throw new IllegalArgumentException(...);
}
```
If invalid objects can't be built, no later code needs to check them.

**Gotcha:** `DebateReport` holds `double[]` arrays. The record stops you from reassigning
the field, but someone could still change the array's *contents*. Records are only
*shallowly* immutable. We're safe because `Debate` passes in brand-new copies.

### 2.2 Enums (`Outcome`)
A fixed set of named values. Better than strings ("absorbed") or numbers (0, 1, 2...):
- typos are compile errors
- enums can carry data (`meaning()`) and methods
- `Outcome.values()` lists them all, and `o.ordinal()` gives each one's position, which is
  how the experiment counts outcomes in a plain `int[]` (`counts[outcome.ordinal()]++`)

**Interview angle:** enums plus `switch` make "state machine" questions clean.

### 2.3 Switch expressions (`M2Experiment.run`)
```java
int target = switch (cond.target()) {
    case CORE -> core;
    case PERIPHERY -> periphery;
    case RANDOM -> new SplittableRandom(seed).nextInt(web.size());
};
```
Modern Java's switch *returns a value*, and with enums the compiler checks that **every
case is covered**. Add a fourth Target and this line refuses to compile until you
handle it.

### 2.4 Deep vs. shallow copy (`Agent.copy`) ⭐ classic bug
```java
this.credence = original.credence.clone();   // deep: a new array, same numbers
// this.credence = original.credence;        // shallow: BOTH minds share ONE array
```
With a shallow copy, arguing with the copy would secretly rewrite the original, and
every condition in the experiment would contaminate the next. The check
`copy() is deep...` exists to catch exactly this.

Note what *is* shared: `web`. That's fine, because a `Web` never changes after it's built.
**Share immutable things; copy mutable things.**

### 2.5 Order matters in classification (`Debate.classify`)
```java
if (flipped >= ...)       return CONVERSION;   // check the most extreme case first
if (shift <= -threshold)  return BACKFIRE;
if (shift <  threshold)   return rippleSize > 0 ? DEFLECTED : ABSORBED;
if (rippleSize >= 3)      return RIPPLE;
return MOVED;
```
A conversion also moves the target, so if the RIPPLE check came first, conversions would
be mislabeled. Each `if` can assume the earlier ones were false. `classify` is
package-private and `static`, so Checks can test it directly with made-up numbers.

### 2.6 A paired experiment design (`M2Experiment`)
Every condition (target × strength) runs on **the same 10,000 settled minds**, each
getting a fresh deep copy. Differences between conditions can only come from the
argument, not from one condition happening to draw stubborner minds. This is the
same logic as a within-subjects study in psychology.

### 2.7 Parallel work with deterministic totals
```java
indices.forEach(i -> { ... outcome[i] = report.outcome().ordinal(); ... });  // parallel
for (int i = 0; i < n; i++) counts[ci][outcome[i]]++;                       // serial
```
Threads write only their own slot. The adding-up happens afterwards, in one thread, in
a fixed order. Why bother? **Floating-point addition isn't associative:** `(a+b)+c` can
differ from `a+(b+c)` in the last digit. Summing in whatever order threads finish would
make results differ run to run. The check `M2 experiment: parallel == serial, exactly`
guards this.

### 2.8 Writing a CSV safely (`writeCsv`)
- **try-with-resources** (`try (PrintWriter out = ...) { }`) closes the file even if an
  exception is thrown halfway through.
- **`Locale.ROOT`** forces `0.25`, not `0,25`. On a computer set to, say, German, plain
  `String.format` writes decimal commas, and the CSV breaks.
- Columns come from `Outcome.values()`, so a new outcome automatically gets a column.
  (The first version listed them by hand, and DEFLECTED silently went missing.
  Hard-coded lists drift out of sync. Derive them.)

### 2.9 Controls
Strength 0 is in every sweep. If the "no treatment" condition ever shows an effect,
something is wrong with the method, not the mind. Any experiment you'd publish needs one.

### 2.10 Java to R
Java does the heavy simulation; R does the analysis and charts. The CSV is the contract
between them. `analysis/m2_plot.R` uses only base R (no packages to install):
`read.csv`, a matrix of shares, and `barplot` with stacked bars.

---

## 3. Your turn

### Predict FIRST (before looking at the chart or CSV)
Write your answers in `notes.md`, then open `results/m2_outcomes.png`:

1. Arguing against the **core**: as strength goes from 0 to 16, what happens?
2. Arguing against the **periphery**: is it easier or harder to make a *lasting* change
   than with the core? Does strength help?
3. Which outcome will be most common overall, and why?
4. Will BACKFIRE ever happen in this model? (Hint: nothing in the rules pushes *away* from
   an argument... or does it?)

### Explain-back
1. Why does `Debate.argue` change the listener, and how does the experiment stop one
   condition's debate from affecting the next?
2. What exactly goes wrong with `this.credence = original.credence` in `copy`?
3. Why is CONVERSION checked before RIPPLE?
4. Why are the totals summed *after* the parallel loop, in a separate serial loop?
5. What is the strength-0 control protecting us from?

### One change by hand
Add a `Target.HUB_NEIGHBOR` condition: argue against a belief directly linked to the core
(the core's strongest neighbor). The compiler will show you every `switch` you need to
update. Run the sweep and add it to the plot.

### One rebuild from memory
Rewrite `Debate.classify` from memory, then run `./check.sh`. The classify checks will
tell you if your order is wrong.

### Practice (Track B, no AI)
- Implement a deep copy of a 2D array (`int[][]`). Why doesn't `grid.clone()` alone work?
- "Copy List with Random Pointer" (a classic deep-copy interview problem)
