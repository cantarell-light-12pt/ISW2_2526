package it.uniroma2.dicii.isw2.ml.impl;

import it.uniroma2.dicii.isw2.ml.DatasetPredictor;
import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.Predictions;
import weka.classifiers.Classifier;
import weka.core.Instance;
import weka.core.Instances;
import weka.core.Utils;

import java.util.BitSet;

/**
 * Predicts a dataset with a Weka model, one row at a time, through the class the model answers with.
 * <p>
 * The buggy class is found by its value, as the dataset writes it, and never by its position: the
 * values of the label are numbered in the order a file introduces them, so it is the label of each
 * dataset that has to be asked which of them is buggy.
 */
public class WekaDatasetPredictor implements DatasetPredictor {

    private final String positiveClass;

    /**
     * @param positiveClass the label of the buggy class, as it reads in the dataset
     */
    public WekaDatasetPredictor(String positiveClass) {
        this.positiveClass = positiveClass;
    }

    @Override
    public Predictions predict(Classifier model, Instances data) throws MlException {
        if (data.classIndex() < 0) {
            throw new MlException("No attribute of " + data.relationName() + " is set as the label, so "
                    + "the answers of a model on it cannot be told buggy or not");
        }
        int buggy = data.classAttribute().indexOfValue(positiveClass);
        if (buggy < 0) {
            throw new MlException("The label of " + data.relationName() + " has no value '" + positiveClass
                    + "' the buggy class could be read off");
        }
        BitSet actualBuggy = new BitSet(data.numInstances());
        BitSet predictedBuggy = new BitSet(data.numInstances());
        for (int i = 0; i < data.numInstances(); i++) {
            Instance row = data.instance(i);
            if (row.classIsMissing()) {
                throw new MlException("Row " + i + " of " + data.relationName() + " is not labelled, so "
                        + "the answer of a model on it could not be compared with anything");
            }
            actualBuggy.set(i, (int) row.classValue() == buggy);
            predictedBuggy.set(i, (int) answer(model, row, i) == buggy);
        }
        return new Predictions(data.numInstances(), actualBuggy, predictedBuggy);
    }

    /**
     * @param model the trained model
     * @param row   the row to ask it about
     * @param index the number of the row, named in the report of a failure
     * @return the index of the class the model answers with
     * @throws MlException if it cannot answer, or answers with no class at all
     */
    private static double answer(Classifier model, Instance row, int index) throws MlException {
        double prediction;
        try {
            prediction = model.classifyInstance(row);
        } catch (Exception e) {
            // Weka reports every failure to classify as a bare Exception, which leaves nothing more
            // specific to catch
            throw new MlException("The model could not classify row " + index + " of "
                    + row.dataset().relationName(), e);
        }
        if (Utils.isMissingValue(prediction)) {
            throw new MlException("The model answered no class for row " + index + " of "
                    + row.dataset().relationName());
        }
        return prediction;
    }

}
