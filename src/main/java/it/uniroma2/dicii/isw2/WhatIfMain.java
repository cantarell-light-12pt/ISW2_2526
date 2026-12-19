package it.uniroma2.dicii.isw2;

/**
 * Builds the datasets the what-if study on the code smells is run over, out of the dataset
 * {@link DatasetCreationMain} builds, trains a model on the first of them and counts, with its answers on
 * the others, how many buggy classes a quality gate on the smells could have spared.
 * <p>
 * An entry point of its own, as {@link MlMain} is: what it does takes seconds, and should cost neither
 * re-mining the project nor cross-validating every model.
 */
public class WhatIfMain {

    public static void main(String[] args) {
        WhatIfWorkflow workflow = new WhatIfWorkflow();
        workflow.execute();
    }

}
