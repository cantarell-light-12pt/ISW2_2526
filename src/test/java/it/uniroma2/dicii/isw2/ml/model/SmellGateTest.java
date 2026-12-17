package it.uniroma2.dicii.isw2.ml.model;

import it.uniroma2.dicii.isw2.metrics.Metric;
import org.junit.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Checks that each gate zeroes the smells from the most severe down to its own threshold, and that the
 * gates are nested.
 */
public class SmellGateTest {

    @Test
    public void testEachGateZeroesTheSeveritiesUpToItsThreshold() {
        assertEquals(EnumSet.of(Metric.BS), SmellGate.BLOCKER.zeroedMetrics());
        assertEquals(EnumSet.of(Metric.BS, Metric.HS), SmellGate.HIGH.zeroedMetrics());
        assertEquals(EnumSet.of(Metric.BS, Metric.HS, Metric.MS), SmellGate.MEDIUM.zeroedMetrics());
        assertEquals(EnumSet.of(Metric.BS, Metric.HS, Metric.MS, Metric.LS), SmellGate.MINOR.zeroedMetrics());
        assertEquals(EnumSet.of(Metric.BS, Metric.HS, Metric.MS, Metric.LS, Metric.IS),
                SmellGate.INFO.zeroedMetrics());
    }

    @Test
    public void testEachGateCoversTheOneBeforeIt() {
        SmellGate[] gates = SmellGate.values();
        for (int i = 1; i < gates.length; i++) {
            Set<Metric> previous = gates[i - 1].zeroedMetrics();
            Set<Metric> current = gates[i].zeroedMetrics();
            assertTrue(gates[i] + " does not cover " + gates[i - 1], current.containsAll(previous));
            assertEquals(previous.size() + 1, current.size());
        }
    }

    @Test
    public void testTheLabelsAreTheNamesOfTheThresholdMetrics() {
        for (SmellGate gate : SmellGate.values()) {
            assertEquals(gate.getThreshold().getMetric().name(), gate.getLabel());
        }
    }

}
