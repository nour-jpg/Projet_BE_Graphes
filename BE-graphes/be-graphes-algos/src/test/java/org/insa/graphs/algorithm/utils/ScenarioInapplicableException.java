package org.insa.graphs.algorithm.utils;

public class ScenarioInapplicableException extends Exception {
    
    private final int Origin;
    private final int Dest;

    public ScenarioInapplicableException(int Origin, int Dest, String message) {
        super("Scénario " + Origin + "->" + Dest + " inapplicable : " + message);
        this.Origin = Origin;
        this.Dest   = Dest;
    }
}
