package it.uniroma2.dicii.isw2.ml.model;

/**
 * How strongly a metric of the dataset moves with the label: Spearman's rank correlation between the
 * values the metric takes and whether each class is buggy.
 * <p>
 * Positive when the buggy classes tend to read higher in the metric, negative when they tend to read
 * lower, and not a number when there is nothing to correlate — a metric reading the same in every row,
 * or a label whose rows are all of one class.
 *
 * @param metric the name of the metric, as it reads in the dataset
 * @param rho    the correlation, between -1 and 1, or not a number when it cannot be told
 * @param rows   how many rows it was computed over, i.e. those the metric is measured in
 */
public record LabelCorrelation(String metric, double rho, int rows) {
}
