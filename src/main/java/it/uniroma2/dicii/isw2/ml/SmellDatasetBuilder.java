package it.uniroma2.dicii.isw2.ml;

import it.uniroma2.dicii.isw2.ml.exception.MlException;
import it.uniroma2.dicii.isw2.ml.model.SmellGate;
import weka.core.Instances;

/**
 * Builds, out of a dataset, the datasets the what-if study on the code smells is run over: the classes
 * holding at least one smell, those holding none, and the whole dataset as it would read had a quality
 * gate kept some severities of smell out of the project.
 * <p>
 * Whatever comes out keeps the header of the dataset it was built from, the columns naming each row and
 * the label included, so that it can be written out as that one would be and a prediction on a row can
 * be traced back to the class it is about. The rows keep the order they were handed in, and the dataset
 * handed in is never written into.
 */
public interface SmellDatasetBuilder {

    /**
     * @param data the dataset to select from
     * @return its rows counting at least one smell, of any severity
     * @throws MlException if the dataset does not count the smells of every row
     */
    Instances withSmells(Instances data) throws MlException;

    /**
     * @param data the dataset to select from
     * @return its rows counting no smell, of any severity
     * @throws MlException if the dataset does not count the smells of every row
     */
    Instances withoutSmells(Instances data) throws MlException;

    /**
     * @param data the dataset to pass through the gate
     * @param gate which severities of smell to zero
     * @return every row of the dataset, with the smells the gate covers counted as zero
     * @throws MlException if the dataset does not count the smells of every row
     */
    Instances gated(Instances data, SmellGate gate) throws MlException;

}
