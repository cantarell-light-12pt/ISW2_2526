package it.uniroma2.dicii.isw2.ml.impl;

import it.uniroma2.dicii.isw2.ml.SmellDatasetBuilder;
import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.SmellGate;
import org.junit.Test;
import weka.core.Attribute;
import weka.core.DenseInstance;
import weka.core.Instance;
import weka.core.Instances;
import weka.core.Utils;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Checks that the classes with a smell and those without split the dataset in two, that a gate zeroes
 * the smells it covers and nothing else, and that the dataset handed in is never written into.
 */
public class WekaSmellDatasetBuilderTest {

    private static final List<String> SMELLS = List.of("BS", "HS", "MS", "LS", "IS");

    /**
     * The smells of each row, BS to IS. The third holds an info smell alone, which still counts.
     */
    private static final double[][] SMELL_COUNTS = {
            {0, 0, 0, 0, 0},
            {1, 2, 3, 4, 5},
            {0, 0, 0, 0, 1},
            {0, 0, 0, 0, 0},
            {0, 3, 0, 1, 0}
    };

    private static final int LOC = 2;

    private final SmellDatasetBuilder builder = new WekaSmellDatasetBuilder();

    @Test
    public void testTheRowsWithAndWithoutSmellsSplitTheDataset() throws MlException {
        Instances data = dataset();

        Instances withSmells = builder.withSmells(data);
        Instances withoutSmells = builder.withoutSmells(data);

        assertEquals(List.of("C1", "C2", "C4"), classNames(withSmells));
        assertEquals(List.of("C0", "C3"), classNames(withoutSmells));
        assertTrue(data.equalHeaders(withSmells));
        assertTrue(data.equalHeaders(withoutSmells));
    }

    @Test
    public void testAGateZeroesTheSmellsItCoversAlone() throws MlException {
        Instances data = dataset();

        Instances gated = builder.gated(data, SmellGate.HIGH);

        assertTrue(data.equalHeaders(gated));
        assertEquals(data.numInstances(), gated.numInstances());
        for (int i = 0; i < gated.numInstances(); i++) {
            Instance row = gated.instance(i);
            assertEquals(0, value(row, "BS"), 0);
            assertEquals(0, value(row, "HS"), 0);
            assertEquals(SMELL_COUNTS[i][2], value(row, "MS"), 0);
            assertEquals(SMELL_COUNTS[i][3], value(row, "LS"), 0);
            assertEquals(SMELL_COUNTS[i][4], value(row, "IS"), 0);
            assertEquals(data.instance(i).value(LOC), row.value(LOC), 0);
            assertEquals(data.instance(i).classValue(), row.classValue(), 0);
        }
    }

    @Test
    public void testTheDatasetHandedInIsNotWrittenInto() throws MlException {
        Instances data = dataset();
        List<double[]> before = new ArrayList<>();
        data.forEach(row -> before.add(row.toDoubleArray()));

        builder.withSmells(data);
        builder.withoutSmells(data);
        for (SmellGate gate : SmellGate.values()) {
            builder.gated(data, gate);
        }

        for (int i = 0; i < data.numInstances(); i++) {
            assertArrayEquals(before.get(i), data.instance(i).toDoubleArray(), 0);
        }
    }

    @Test
    public void testARowWhoseSmellsWereNeverCountedIsRefused() {
        Instances data = dataset();
        data.instance(3).setValue(data.attribute("MS"), Utils.missingValue());

        assertThrows(MlException.class, () -> builder.withoutSmells(data));
        assertThrows(MlException.class, () -> builder.gated(data, SmellGate.INFO));
    }

    @Test
    public void testADatasetWithoutTheSmellColumnsIsRefused() {
        Instances data = dataset();
        data.deleteAttributeAt(data.attribute("IS").index());

        assertThrows(MlException.class, () -> builder.withSmells(data));
    }

    /**
     * @return a row per entry of {@link #SMELL_COUNTS}: a release, a class, a size, the five smells and
     * the label, alternating buggy and not
     */
    private static Instances dataset() {
        ArrayList<Attribute> attributes = new ArrayList<>();
        attributes.add(new Attribute("Version", (List<String>) null));
        attributes.add(new Attribute("ClassName", (List<String>) null));
        attributes.add(new Attribute("LOC"));
        SMELLS.forEach(name -> attributes.add(new Attribute(name)));
        attributes.add(new Attribute("Buggy", List.of("0", "1")));
        Instances data = new Instances("PROJECT", attributes, SMELL_COUNTS.length);
        data.setClassIndex(attributes.size() - 1);
        for (int i = 0; i < SMELL_COUNTS.length; i++) {
            double[] values = new double[attributes.size()];
            values[0] = data.attribute(0).addStringValue("1.0.0");
            values[1] = data.attribute(1).addStringValue("C" + i);
            values[LOC] = 100.0 + i;
            System.arraycopy(SMELL_COUNTS[i], 0, values, LOC + 1, SMELLS.size());
            values[attributes.size() - 1] = i % 2;
            data.add(new DenseInstance(1.0, values));
        }
        return data;
    }

    private static List<String> classNames(Instances data) {
        List<String> names = new ArrayList<>();
        data.forEach(row -> names.add(row.stringValue(1)));
        return names;
    }

    private static double value(Instance row, String attribute) {
        return row.value(row.dataset().attribute(attribute));
    }

}
