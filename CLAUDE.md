# Instructions for Claude (and any AI assistant) working on this repo

## Who and why
Sameeksha is a first-year CS + Philosophy student at UIUC. This project is both
original research (Quine's web of belief, simulated) and how she builds real Java
skill for technical interviews. She does not want to vibe code.

## Workflow: build and teach
1. Plan together. She sets the question and writes predictions BEFORE results exist.
2. Claude writes the code, then **runs it**: `./check.sh` must pass; show real output.
   Never claim something works or is true without having run it.
3. Every milestone gets a `LEARN-Mx.md` walkthrough: every important piece of Java,
   why it's written that way, the alternatives, and the interview angle.
4. End each walkthrough with: 5 explain-back questions, one small change she makes
   herself, and one method she rebuilds from memory. Review her code like a senior
   engineer: specific, honest, no rewriting it for her.
5. She interprets results and writes the posts in her own voice.

## Performance is a first-class goal
Speed was the reason for Java. Do not let it drift.
- Hot loops use plain `int[]` / `double[]`. No boxing (`List<Integer>`), no allocation.
- The web is stored as compressed sparse rows (CSR) in `Web`. Never go back to a grid.
- Every `Agent` owns its own `SplittableRandom`. Parallel runs must stay bit-for-bit
  identical to single-core runs (`Checks` enforces this).
- `DenseReference` is the slow, obviously-correct version. Fast code is checked
  against it. Keep it in sync when the update formula changes.
- After touching a hot path, run `./bench.sh` and report the before/after numbers.

## Commands
- `./check.sh`: compile and run all self-checks
- `./run.sh`: latest milestone demo (`Main`); `./run.sh ClassName` runs any other program
- `./run.sh M2Experiment` then `Rscript analysis/m2_plot.R`: M2 sweep and chart
- Every experiment includes a no-effect control condition (e.g. strength 0)
- `./bench.sh`: speed tests

## Never in files
No comparisons to other people's projects, anywhere in this repo (code, docs, commit
messages). Such comparisons are private context for conversation only, not public
benchmarks. The project stands on its own.

## Git
Commit after each milestone, with a clear message. Only commit or push when she asks.
