# M2: what does an argument do, by target and strength?
# Run from the project folder:  Rscript analysis/m2_plot.R
# Reads  results/m2_strength_sweep.csv  (made by ./run.sh M2Experiment)
# Writes results/m2_outcomes.png
#
# Base R only, no packages to install.

d <- read.csv("results/m2_strength_sweep.csv")
outcomes <- c("absorbed", "deflected", "moved", "ripple", "conversion", "backfire")
colors   <- c("#c9c4b5", "#6c8ebf", "#82b366", "#d6a64f", "#b85450", "#7a3e9d")

png("results/m2_outcomes.png", width = 1500, height = 560, res = 130)
par(mfrow = c(1, 3), mar = c(4.5, 4.5, 3, 1), oma = c(0, 0, 0, 9))

titles <- c(CORE = "the most central belief", PERIPHERY = "the least central belief",
            RANDOM = "a random belief")
for (t in names(titles)) {
  rows <- d[d$target == t, ]
  shares <- t(as.matrix(rows[, outcomes])) * 100   # one column per strength
  barplot(shares, names.arg = rows$strength, col = colors, border = NA,
          main = paste("Arguing against", titles[[t]]),
          xlab = "argument strength", ylab = "% of 10,000 minds", ylim = c(0, 100), las = 1)
}

par(fig = c(0, 1, 0, 1), oma = c(0, 0, 0, 0), mar = c(0, 0, 0, 0), new = TRUE)
plot(0, 0, type = "n", bty = "n", xaxt = "n", yaxt = "n")
legend("right", legend = rev(outcomes), fill = rev(colors), border = NA, bty = "n", inset = 0.01)
invisible(dev.off())
cat("Saved results/m2_outcomes.png\n")
