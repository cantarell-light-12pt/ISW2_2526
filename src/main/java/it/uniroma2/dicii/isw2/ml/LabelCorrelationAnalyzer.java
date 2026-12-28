package it.uniroma2.dicii.isw2.ml;

import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.LabelCorrelation;
import weka.core.Instances;

import java.util.List;

/**
 * Measures how strongly each metric of a dataset moves with its label, one metric at a time.
 * <p>
 * What it says is what any model of the dataset has to work with: a metric moving with the label is
 * one a model can tell the buggy classes by, and one that does not is one zeroing changes little of
 * what a model answers. It says nothing of why: two metrics moving with the label may well be moving
 * with each other, and neither need be the cause.
 */
public interface LabelCorrelationAnalyzer {

    /**
     * @param data the rows to measure, without the columns naming them, every attribute but the label
     *             a metric and the label set as the class. They are not written into
     * @return one correlation per metric, in the order the dataset holds them
     * @throws MlException if the label is not the class of a classifier, has no buggy value, or an
     *                     attribute is not a number
     */
    List<LabelCorrelation> correlate(Instances data) throws MlException;

}
