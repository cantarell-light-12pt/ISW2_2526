package it.uniroma2.dicii.isw2.ml.impl;

import it.uniroma2.dicii.isw2.dataset.impl.CsvDatasetWriter;
import it.uniroma2.dicii.isw2.metrics.Metric;
import it.uniroma2.dicii.isw2.metrics.model.SmellSeverity;
import it.uniroma2.dicii.isw2.ml.SmellDatasetBuilder;
import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.SmellGate;
import weka.core.Attribute;
import weka.core.Instance;
import weka.core.Instances;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Builds the what-if datasets out of Weka instances, reading the smell counts off the columns named
 * after their metrics, as {@link CsvDatasetWriter} names them.
 * <p>
 * A row whose smells were never counted — the extraction leaves them blank when PMD could not be run —
 * is refused rather than taken for a row smelling of nothing: whether it belongs to the classes with a
 * smell or to those without cannot be told, and zeroing a count that is not there would put a number
 * where the dataset says it has none.
 */
public class WekaSmellDatasetBuilder implements SmellDatasetBuilder {

    @Override
    public Instances withSmells(Instances data) throws MlException {
        return filter(data, true);
    }

    @Override
    public Instances withoutSmells(Instances data) throws MlException {
        return filter(data, false);
    }

    @Override
    public Instances gated(Instances data, SmellGate gate) throws MlException {
        List<Attribute> smells = smellAttributes(data);
        List<Attribute> zeroed = new ArrayList<>();
        for (Metric metric : gate.zeroedMetrics()) {
            zeroed.add(data.attribute(metric.name()));
        }
        Instances gatedData = new Instances(data);
        for (int i = 0; i < gatedData.numInstances(); i++) {
            Instance row = gatedData.instance(i);
            checkCounted(row, smells);
            zeroed.forEach(attribute -> row.setValue(attribute, 0));
        }
        return gatedData;
    }

    /**
     * @param data   the dataset to select from
     * @param smelly whether to keep the rows counting a smell, or those counting none
     * @return the rows kept, in the order the dataset holds them, under its header
     * @throws MlException if the dataset does not count the smells of every row
     */
    private static Instances filter(Instances data, boolean smelly) throws MlException {
        List<Attribute> smells = smellAttributes(data);
        Predicate<Instance> hasSmells = row -> smells.stream().anyMatch(attribute -> row.value(attribute) > 0);
        Instances kept = new Instances(data, 0);
        for (int i = 0; i < data.numInstances(); i++) {
            Instance row = data.instance(i);
            checkCounted(row, smells);
            if (hasSmells.test(row) == smelly) {
                // Instances.add copies the row, so the dataset handed in is left as it was
                kept.add(row);
            }
        }
        return kept;
    }

    /**
     * @param data the dataset to read the smells of
     * @return the columns counting its smells, one per severity
     * @throws MlException if any of them is missing, or holds something other than a count
     */
    private static List<Attribute> smellAttributes(Instances data) throws MlException {
        List<Attribute> smells = new ArrayList<>();
        for (SmellSeverity severity : SmellSeverity.values()) {
            String name = severity.getMetric().name();
            Attribute attribute = data.attribute(name);
            if (attribute == null || !attribute.isNumeric()) {
                throw new MlException("The dataset '" + data.relationName() + "' holds no numeric column "
                        + name + " counting the " + severity.name().toLowerCase(Locale.ROOT) + " smells of a class");
            }
            smells.add(attribute);
        }
        return smells;
    }

    /**
     * @param row    a row of the dataset
     * @param smells the columns counting its smells
     * @throws MlException if any of them was left blank
     */
    private static void checkCounted(Instance row, List<Attribute> smells) throws MlException {
        for (Attribute smell : smells) {
            if (row.isMissing(smell)) {
                throw new MlException("The " + smell.name() + " smells of " + describe(row) + " were "
                        + "never counted: whether it holds a smell cannot be told");
            }
        }
    }

    /**
     * @param row a row of the dataset
     * @return the class and release it is about, if the columns naming them are on it
     */
    private static String describe(Instance row) {
        List<String> identity = CsvDatasetWriter.IDENTITY_COLUMNS;
        Attribute version = row.dataset().attribute(identity.getFirst());
        Attribute className = row.dataset().attribute(identity.getLast());
        if (version == null || className == null) {
            return "a row";
        }
        return "class " + row.stringValue(className) + " at release " + row.stringValue(version);
    }

}
