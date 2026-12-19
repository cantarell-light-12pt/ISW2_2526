package it.uniroma2.dicii.isw2.ml;

import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.Predictions;
import weka.classifiers.Classifier;
import weka.core.Instances;

/**
 * Asks a trained model about every row of a dataset, and keeps its answers beside the labels.
 * <p>
 * The model is handed in rather than trained here: what the what-if study asks of it is to answer, on
 * datasets it was not trained on, as the very model a {@link ModelTrainer} handed over would.
 */
public interface DatasetPredictor {

    /**
     * @param model the trained model
     * @param data  the rows to predict, labelled, with their class attribute set and under the header the
     *              model was trained on. They are not written into
     * @return what the model answered about each, beside what the dataset says of it
     * @throws MlException if the rows carry no label the buggy class can be read off, or the model cannot
     *                     answer about one of them
     */
    Predictions predict(Classifier model, Instances data) throws MlException;

}
