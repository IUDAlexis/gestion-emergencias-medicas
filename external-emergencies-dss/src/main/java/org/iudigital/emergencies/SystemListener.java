package org.iudigital.emergencies;

public interface SystemListener {
    void onLog(String message);
    void onStateChange();
    void onStatsUpdate(long totalEmergencies, long completed, double avgResponseMs);
}

