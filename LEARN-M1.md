# Learn M1: one mind settles, fast

What we built: a web of belief stored for speed, minds that settle on it, many minds
settling in parallel, checks that prove it's correct, and benchmarks that prove it's fast.

**Read the code in this order:** `Config` → `Web` → `Agent` → `Population` →
`DenseReference` → `Checks` → `Benchmark`. Keep this file open beside it.

---

## 1. The results first

### Before vs. after: one settling round
| Beliefs | Links | Sparse (now) | Memory | Dense grid (before) | Memory | Speedup |
|---:|---:|---:|---:|---:|---:|---:|
| 30 | 57 | 0.005 ms | 1 KB | 0.003 ms | 7 KB | 1× (dense wins!) |
| 300 | 597 | 0.013 ms | 16 KB | 0.065 ms | 720 KB | 5× |
| 3,000 | 5,997 | 0.047 ms | 156 KB | 6.3 ms | 72 MB | 135× |
| 10,000 | 19,997 | 0.16 ms | 520 KB | 69 ms | 800 MB | **434×** |
| 100,000 | 199,997 | 2.1 ms | 5 MB | impossible | 80 GB | ∞ |

### A whole society: 10,000 minds × 1,000 beliefs, settled completely
| | |
|---|---|
| one core | 43.7 s |
| all 8 cores | **9.0 s** (4.9× faster) |
| throughput | ~206 million belief updates per second |
| memory | 52 KB for the shared web + 200 MB for all minds |
| 1 core vs. 8 cores | **bit-for-bit identical results** |

Three things here are worth understanding, not just admiring:

1. **At 30 beliefs the "slow" version wins.** Optimizations have overhead. The grid
   version does dumb, predictable work that CPUs are great at, while CSR adds an extra
   lookup per link. Optimization only pays off at scale. Always measure; never assume.
2. **8 cores gave 4.9×, not 8×.** Your Mac's cores aren't identical: the M3 has 4 fast
   "performance" cores and 4 slower "efficiency" cores, so ~5× is about what to expect. The cores also share memory
   bandwidth, and splitting work has a small cost. Near-perfect scaling is rare.
3. **Big webs settle slower:** about 185 rounds at 1,000 beliefs vs. 30–50 at 30 beliefs.
   That's a *science* observation, not a speed one. Worth a note in your lab log.

---

## 2. Concept by concept

### 2.1 Sparse vs. dense graphs (`Web.java`) ⭐ classic interview topic
A graph can be stored as:
- **an adjacency matrix:** an n×n grid. O(n²) memory. "Are i and j linked?" is O(1).
  "List i's neighbors" is O(n), even if i has 2 neighbors.
- **adjacency lists:** for each node, just its neighbors. O(n + links) memory.
  Listing neighbors is O(degree).

Real-world graphs (social networks, the web, our beliefs) are **sparse**: links ≪ n².
So lists win. **CSR** is the fastest form of adjacency lists: instead of an
`ArrayList` per belief (thousands of small objects scattered around memory), it uses
three flat arrays:

```java
// Belief i's links live at positions start[i] .. start[i+1]-1
for (int k = start[i]; k < start[i + 1]; k++) {
    int j = neighbor[k];      // who
    double w = weight[k];     // how strongly
}
```

*Interview line:* "I switched from an adjacency matrix to CSR because the graph was
sparse. Memory went from O(n²) to O(n + E), a 10,000-node web went from 800 MB to
0.5 MB, and settling got 434× faster."

### 2.2 Prefix sums (`Web` constructor, pass 2)
To build `start[]`, count each belief's links, then keep a running total:

```
degree = [2, 2, 2]
start  = [0, 2, 4, 6]      // start[i+1] = start[i] + degree[i]
```

Prefix sums turn "how many" into "where does it begin." They show up constantly in
interview problems (subarray sums, range queries).

### 2.3 Preferential attachment with one array (`Web.generate`)
`linkEnds` gets a belief's index added every time that belief gains a link. A belief
with 10 links appears 10 times, so `linkEnds[rng.nextInt(ends)]` picks it 10× more
often than a belief with 1 link. That's weighted random choice with no math at all.
It's the classic trick for generating "rich get richer" networks.

### 2.4 Avoiding boxing
`List<Integer>` stores each number as a separate `Integer` object on the heap.
`int[]` stores raw numbers side by side. In hot loops, that difference is huge:
fewer objects for the garbage collector, and memory the CPU can stream through.
That's why `chosen` in `generate` is a tiny `int[]` with a loop-based `contains`,
not a `HashSet<Integer>`.

**When boxing is fine:** code that rarely runs. `Builder` uses a `HashSet<Long>`,
and `beliefsByCentrality` uses `Integer[]`. Optimize where time is actually spent.

### 2.5 The Builder pattern and array doubling (`Web.Builder`)
```java
Web web = new Web.Builder(3).link(0, 1, 0.5).link(1, 2, -0.8).build();
```
- Each `link(...)` returns `this`, so calls chain ("fluent interface").
- `Web` itself is **immutable**: once built, it never changes, so sharing one web
  across 8 threads is automatically safe.
- When the arrays fill up, they **double** (`Arrays.copyOf(from, links * 2)`).
  That's exactly how `ArrayList` works inside. Doubling makes adding "amortized O(1)":
  occasional big copies, but cheap on average. Another interview favorite.

### 2.6 The hot loop (`Agent.settleInOrder`)
```java
double pull = (pressure == null) ? 0 : pressure[i];
for (int k = start[i]; k < start[i + 1]; k++) {
    pull += weight[k] * credence[neighbor[k]];
}
```
- Fields are copied into **local variables** first (`int[] start = web.start;`). That
  keeps the formula readable, and it makes the JIT compiler's job easier.
- `credence[i] += change` happens **immediately**, so beliefs later in the same round
  see the update. That's called *asynchronous* updating, and it's more stable than
  updating everything at once.

### 2.7 Counting each link once (`Agent.dissonance`)
Every link is stored twice (from both ends). `if (j > i)` counts it only from its
smaller end. Without that, dissonance would be exactly double. The triangle check
(`-3`, not `-6`) exists to catch this bug.

### 2.8 Fisher-Yates shuffle (`Agent.shuffleOrder`) ⭐ interview classic
```java
for (int i = order.length - 1; i > 0; i--) {
    int j = rng.nextInt(i + 1);   // 0..i inclusive
    swap(order, i, j);
}
```
O(n), in place, and every permutation equally likely. A common bug is
`rng.nextInt(order.length)` instead of `nextInt(i + 1)`: it still shuffles, but some
orders become more likely than others.

### 2.9 Loops until convergence (`Agent.settle`)
Two exit conditions: "nothing moved more than `tolerance`" (success) and "hit
`maxRounds`" (a safety net, so a bug can't loop forever). Always have both.

### 2.10 Reproducible randomness across threads (`Agent`, `Population`)
- **One seed, one result.** A run you can't repeat isn't science.
- **Each mind owns a `SplittableRandom`.** If all minds shared one generator, the
  threads would fight over it (slow), *and* the order of random numbers would depend on
  which thread got there first, so results would change from run to run.
- **Seeds derived from the index:** `seedFor(base, i)`. Mind 4,217 gets the same seed
  no matter which thread runs it.

### 2.11 Parallel streams, and when they're safe (`Population`)
```java
IntStream.range(0, minds.length).parallel()
        .forEach(i -> rounds[i] = minds[i].settle(config, null));
```
Java splits 0..n-1 across all cores. This is safe because **each index writes only its
own slot** and reads only shared data that never changes (the web).

What would be **unsafe**:
```java
int total = 0;
IntStream.range(0, n).parallel().forEach(i -> total += rounds[i]);  // won't even compile
```
Two threads can read `total` at the same moment, both add, and one update is lost.
That's a **race condition**. Java refuses to compile this exact code (lambdas can't
change local variables), but with a field instead of a local it would compile and
silently give wrong answers. The fix is `IntStream...sum()` or atomic types.

### 2.12 Reference implementations and mutation testing (`DenseReference`, `Checks`)
The fast code is clever, and clever code hides bugs. So we kept the dumb version
(a grid, three obvious loops) and check that both produce the same numbers on 100
random webs.

How do we know the checks themselves work? We **planted a bug**: settling skipped
each belief's last link. Two checks failed immediately. That's *mutation testing*,
and it's how you test your tests.

### 2.13 Benchmarking honestly (`Benchmark`)
- **Warm up** first: Java interprets code at first, then the JIT compiles hot code to
  machine code mid-run. Early timings are lies.
- Take the **median** of many runs, not the mean, so one hiccup doesn't distort it.
- Use `System.nanoTime()` for durations, not the wall clock.

---

## 3. Your turn (about 45 minutes)

### Explain-back: answer in your own words (I'll check them)
1. Why is the web stored twice per link, and what would break in `settleInOrder` if it
   were stored only once?
2. Walk through building `start[]` for 4 beliefs with degrees `[1, 3, 0, 2]`.
3. Why does each `Agent` own its own random generator instead of sharing one?
4. Why is `minds[i] = new Agent(...)` safe inside a parallel `forEach`, but `count++`
   wouldn't be?
5. At 30 beliefs the dense version was faster. Why, and what does that teach you about
   optimizing?

### One change by hand
Add a method `int undecidedCount(double threshold)` to `Agent` that returns how many
beliefs have `|credence| < threshold`. Print it in `M1Demo` after each mind settles
(threshold 0.2). Then add a check in `Checks` with a hand-built case where you know
the answer. I'll review it.

### One rebuild from memory
Delete the body of `Agent.dissonance()`, close this file, and rewrite it using the CSR
arrays. Run `./check.sh`. Then do the same for `settleInOrder` if you're up for it.

### Practice problems that use this milestone's ideas (Track B, no AI)
- Shuffle an array (Fisher-Yates)
- Range sum query (prefix sums)
- Number of connected components in a graph (adjacency lists)
- Clone graph

---

## 4. What's next: M2, one argument
Push on one belief "in the room," remove the push "the next morning," and measure what
survived. With this engine we can run every argument strategy on 10,000 minds at once.
