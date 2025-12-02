
package org.iudigital.emergencies;

import java.util.Optional;


public class Prioritizer {

    
    public static double W_SEV = 0.40;
    public static double W_WAIT = 0.20;
    public static double W_PROX = 0.20;
    public static double W_RES = 0.10;
    public static double W_AGE = 0.10;

    
    public static final int MAX_SEVERITY = 5;      
    public static final double WAIT_CAP_MIN = 60.0; 
    public static final double MAX_DISTANCE_KM = 100.0;
    public static final double AGING_RATE_PER_MIN = 0.005; 
    public static final double AGING_CAP = 0.30;

    
    public static double computeScore(Emergency e, ResourceLocator locator) {
        if (e == null) return 0.0;

        
        double sevVal = Math.max(1.0, e.getSeverity().getPriority());
        double normSeverity = Math.min(sevVal / (double) MAX_SEVERITY, 1.0);

        
        long waitMinutes = e.getElapsedTimeInMinutes();
        double normWait = Math.min(waitMinutes / WAIT_CAP_MIN, 1.0);

        
        double distanceKm = e.getDistanceKm();
        double normProx = 1.0 - Math.min(distanceKm / MAX_DISTANCE_KM, 1.0);

        
        double resourceFactor = 1.0;
        if (locator != null) {
            Optional<Double> etaOpt = locator.estimatedEtaMinutes(e);
            if (etaOpt.isPresent()) {
                double eta = etaOpt.get();
                if (eta <= 10) resourceFactor = 1.0;
                else if (eta <= 20) resourceFactor = 0.95;
                else if (eta <= 30) resourceFactor = 0.85;
                else resourceFactor = 0.7;
            } else {
                resourceFactor = 0.75; 
            }
        }

        
        double aging = Math.min(AGING_RATE_PER_MIN * waitMinutes, AGING_CAP);

        double score = W_SEV * normSeverity
                     + W_WAIT * normWait
                     + W_PROX * normProx
                     + W_RES * resourceFactor
                     + W_AGE * aging;

        
        score = Math.max(0.0, Math.min(1.0, score));

        
        return score * 100.0;
    }

    
    public interface ResourceLocator {
        
        Optional<Double> estimatedEtaMinutes(Emergency e);
    }
}

