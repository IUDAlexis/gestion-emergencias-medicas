
package org.iudigital.emergencies;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.iudigital.emergencies.Localization;

public class Emergency implements Comparable<Emergency>{

    private final int id;
    private final EmergencySeverity severity;
    private final String location;
    private final int distanceKm; 
    private final String description;
    private final LocalDateTime createdAt;
    private volatile EmergencyStatus status;
    private volatile int assignedAmbulanced = -1;
    private volatile int assignedMedicalTeam = -1;

    private final AtomicInteger waitTimeBonus = new AtomicInteger(0);

    public Emergency(int id, EmergencySeverity severity, String location, String description) {
        this.id = id;
        this.severity = severity;
        this.location = location;
        this.description = description;
        this.distanceKm = 0;
        this.createdAt = LocalDateTime.now();
        this.status = EmergencyStatus.RECEIVED;
    }

    public Emergency(int id, EmergencySeverity severity, String location, String description, int distanceKm) {
        this.id = id;
        this.severity = severity;
        this.location = location;
        this.description = description;
        this.distanceKm = Math.max(0, distanceKm);
        this.createdAt = LocalDateTime.now();
        this.status = EmergencyStatus.RECEIVED;
    }

    
    public int getId() {
        return id;
    }

    
    public String getLocation() {
        return location;
    }

    
    public EmergencySeverity getSeverity() {
        return severity;
    }

    
    public String getDescription() {
        return description;
    }

    
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    
    public EmergencyStatus getStatus() {
        return status;
    }

    
    public int getAssignedAmbulanced() {
        return assignedAmbulanced;
    }

    
    public int getAssignedMedicalTeam() {
        return assignedMedicalTeam;
    }

    public void setStatus(EmergencyStatus status) {
        this.status = status;
    }

    public void assignResources(int ambulanceId, int medicalTeamId) {
        this.assignedAmbulanced = ambulanceId;
        this.assignedMedicalTeam = medicalTeamId;
    }

    public void incrementWaitTime() {
        waitTimeBonus.addAndGet(10);
    }

    public long getElapsedTimeInMinutes() {
        return ChronoUnit.MINUTES.between(createdAt, LocalDateTime.now());
    }

    public int getTotalPriority() {
        
        int distanceScore = Math.max(0, 50 - distanceKm); 
        return severity.getPriority() + waitTimeBonus.get() + distanceScore;
    }

    public int getDistanceKm() { return distanceKm; }


    @Override
    public int compareTo(Emergency other) {
        int priorityComparison = Integer.compare(other.getTotalPriority(), this.getTotalPriority());
        if (priorityComparison != 0) {
            return priorityComparison;
        }
        return this.createdAt.compareTo(other.createdAt);
    }

    @Override
    public String toString() {
        return "Emergency{" +
            "id=" + id +
            ", severity=" + Localization.severityToSpanish(severity) +
            ", location='" + location + '\'' +
            ", description='" + description + '\'' +
            ", createdAt=" + createdAt +
            ", status=" + Localization.statusToSpanish(status) +
            ", priority=" + getTotalPriority() +
            ", elapsedTime=" + getElapsedTimeInMinutes() + "min" +
            '}';
    }
}

