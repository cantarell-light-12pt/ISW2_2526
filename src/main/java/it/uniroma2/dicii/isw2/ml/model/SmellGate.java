package it.uniroma2.dicii.isw2.ml.model;

import it.uniroma2.dicii.isw2.metrics.Metric;
import it.uniroma2.dicii.isw2.metrics.model.SmellSeverity;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * A quality gate on the code smells of a class: the smells it lets no class keep, from the most severe
 * down to a severity of its own.
 * <p>
 * A gate is what the what-if datasets are built with. Applying one to a dataset sets to zero, in every
 * row, the count of every severity it covers, and leaves the rest of the row as it was: the dataset that
 * comes out describes the same classes as they would read had the project refused every smell that
 * severe. The gates are nested, each one covering what the one before it does and one severity more,
 * which is why the severities are read off the priorities {@link SmellSeverity} maps rather than listed
 * here a second time.
 */
@Getter
@AllArgsConstructor
public enum SmellGate {

    /**
     * Zeroes the blocker smells alone.
     */
    BLOCKER("BS", SmellSeverity.BLOCKER),

    /**
     * Zeroes the high and the blocker smells.
     */
    HIGH("HS", SmellSeverity.HIGH),

    /**
     * Zeroes the medium smells and every more severe one.
     */
    MEDIUM("MS", SmellSeverity.MEDIUM),

    /**
     * Zeroes every smell but the info ones.
     */
    MINOR("LS", SmellSeverity.MINOR),

    /**
     * Zeroes every smell.
     */
    INFO("IS", SmellSeverity.INFO);

    /**
     * How the gate reads in the name of the dataset it builds and in the log.
     */
    private final String label;

    /**
     * The least severe of the severities the gate covers.
     */
    private final SmellSeverity threshold;

    /**
     * @return the smell metrics a dataset passed through this gate reads zero in, i.e. those of every
     * severity at least as severe as its threshold
     */
    public Set<Metric> zeroedMetrics() {
        Set<Metric> zeroed = EnumSet.noneOf(Metric.class);
        for (SmellSeverity severity : SmellSeverity.values()) {
            if (severity.getPriority() <= threshold.getPriority()) {
                zeroed.add(severity.getMetric());
            }
        }
        return Collections.unmodifiableSet(zeroed);
    }

}
