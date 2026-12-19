package it.uniroma2.dicii.isw2.ml;

import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.ModelConfiguration;
import weka.classifiers.Classifier;
import weka.core.Instances;

/**
 * Trains one model on the whole of a dataset, for it to predict rows it was not trained on afterwards.
 * <p>
 * Where a {@link ModelEvaluator} trains a model only to measure it and throws it away, this one hands
 * the model over: what is wanted of it is its answers, not its score. As with the evaluator, the model is
 * named by a {@link ModelConfiguration} and the rows arrive as {@code Instances}, so nothing above it
 * names a Weka class, and the balancing and the feature selection the configuration names are part of
 * the model, run over the rows it is trained on.
 */
public interface ModelTrainer {

    /**
     * @param data          the rows to train on, labelled, with their class attribute set and nothing
     *                      on them a model should not learn from. They are not written into
     * @param configuration which model to train, how to balance the rows and which of their attributes
     *                      to keep
     * @return the trained model
     * @throws MlException if there is nothing to train on, or the model cannot be trained on it
     */
    Classifier train(Instances data, ModelConfiguration configuration) throws MlException;

}
