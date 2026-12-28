package it.uniroma2.dicii.isw2.ml.impl;

import it.uniroma2.dicii.isw2.ml.LabelCorrelationAnalyzer;
import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.LabelCorrelation;
import weka.core.Attribute;
import weka.core.Instance;
import weka.core.Instances;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Measures Spearman's rank correlation between each metric of a dataset and whether its classes are
 * buggy, the label read as 1 for the buggy class and 0 for the other.
 * <p>
 * A rank correlation rather than Pearson's: the metrics are counts, most of them heavily skewed, and
 * whether a bigger class is more likely to be buggy need not grow in a straight line with how much
 * bigger it is. The correlation is Pearson's of the ranks, tied values sharing the mean of the ranks
 * they span. Ties are the rule rather than the exception here — the label has two values, so its ranks
 * are two, and a smell count reads zero in hundreds of rows — and ranking them one after the other in
 * whatever order they came would make the figure depend on the order of the rows.
 * <p>
 * A row is left out of the correlation of a metric it holds no value of, and of nothing else: the rows
 * each correlation is computed over are reported beside it.
 * <p>
 * The buggy class is found by its value, as the dataset writes it, and never by its position, for the
 * reason {@link WekaDatasetPredictor} gives.
 */
public class SpearmanCorrelationAnalyzer implements LabelCorrelationAnalyzer {

    private final String positiveClass;

    /**
     * @param positiveClass the label of the buggy class, as it reads in the dataset
     */
    public SpearmanCorrelationAnalyzer(String positiveClass) {
        this.positiveClass = positiveClass;
    }

    @Override
    public List<LabelCorrelation> correlate(Instances data) throws MlException {
        int buggy = buggyIndex(data);
        List<LabelCorrelation> correlations = new ArrayList<>(data.numAttributes() - 1);
        for (int attribute = 0; attribute < data.numAttributes(); attribute++) {
            if (attribute != data.classIndex()) {
                correlations.add(correlate(data, data.attribute(attribute), buggy));
            }
        }
        return correlations;
    }

    /**
     * @param data the rows to measure
     * @return the index of the buggy value of their label
     * @throws MlException if the label is not the class of a classifier, or has no buggy value
     */
    private int buggyIndex(Instances data) throws MlException {
        if (data.classIndex() < 0 || !data.classAttribute().isNominal()) {
            throw new MlException("The label of " + data.relationName() + " is not set as the class a "
                    + "classifier predicts, so its rows cannot be told buggy or not");
        }
        int buggy = data.classAttribute().indexOfValue(positiveClass);
        if (buggy < 0) {
            throw new MlException("The label of " + data.relationName() + " has no value '" + positiveClass
                    + "' the buggy class could be read off");
        }
        return buggy;
    }

    /**
     * @param data      the rows to measure
     * @param attribute the metric to correlate with the label
     * @param buggy     the index of the buggy value of the label
     * @return how strongly the metric moves with the label, over the rows holding a value of both
     * @throws MlException if the metric is not a number
     */
    private static LabelCorrelation correlate(Instances data, Attribute attribute, int buggy)
            throws MlException {
        if (!attribute.isNumeric()) {
            throw new MlException("The attribute '" + attribute.name() + "' of " + data.relationName()
                    + " is " + Attribute.typeToString(attribute) + ", where every metric is a number");
        }
        double[] metric = new double[data.numInstances()];
        double[] label = new double[data.numInstances()];
        int rows = 0;
        for (Instance row : data) {
            if (!row.isMissing(attribute) && !row.classIsMissing()) {
                metric[rows] = row.value(attribute);
                label[rows] = (int) row.classValue() == buggy ? 1 : 0;
                rows++;
            }
        }
        double rho = pearson(midRanks(Arrays.copyOf(metric, rows)), midRanks(Arrays.copyOf(label, rows)));
        return new LabelCorrelation(attribute.name(), rho, rows);
    }

    /**
     * Ranks the values from 1 up, the smallest first, every run of equal values taking the mean of the
     * ranks it spans.
     *
     * @param values the values to rank
     * @return the rank of each, in the order the values were handed in
     */
    static double[] midRanks(double[] values) {
        Integer[] order = new Integer[values.length];
        Arrays.setAll(order, i -> i);
        Arrays.sort(order, Comparator.comparingDouble(i -> values[i]));
        double[] ranks = new double[values.length];
        int start = 0;
        while (start < order.length) {
            int end = start;
            while (end + 1 < order.length && Double.compare(values[order[end + 1]], values[order[start]]) == 0) {
                end++;
            }
            // Ranks count from 1, so the run from start to end spans start + 1 to end + 1
            double rank = (start + end) / 2.0 + 1;
            for (int i = start; i <= end; i++) {
                ranks[order[i]] = rank;
            }
            start = end + 1;
        }
        return ranks;
    }

    /**
     * @param x the first series
     * @param y the second, as long as the first
     * @return Pearson's correlation of the two, not a number if either holds fewer than two values or
     * reads the same throughout
     */
    static double pearson(double[] x, double[] y) {
        int n = x.length;
        if (n < 2) {
            return Double.NaN;
        }
        double meanX = Arrays.stream(x).average().orElseThrow();
        double meanY = Arrays.stream(y).average().orElseThrow();
        double covariance = 0;
        double varianceX = 0;
        double varianceY = 0;
        for (int i = 0; i < n; i++) {
            double dx = x[i] - meanX;
            double dy = y[i] - meanY;
            covariance += dx * dy;
            varianceX += dx * dx;
            varianceY += dy * dy;
        }
        // Sums of squares, so never below zero: zero is a series reading the same throughout
        if (varianceX <= 0 || varianceY <= 0) {
            return Double.NaN;
        }
        return covariance / Math.sqrt(varianceX * varianceY);
    }

}
