package org.iudigital.emergencies;

public class ResourcesAssignedPayload {
    private final int emergencyId;
    private final int ambulanceId;
    private final int medicalTeamId;
    private final String ambulanceName;
    private final String medicalTeamName;

    public ResourcesAssignedPayload(int emergencyId, int ambulanceId, int medicalTeamId, String ambulanceName, String medicalTeamName) {
        this.emergencyId = emergencyId;
        this.ambulanceId = ambulanceId;
        this.medicalTeamId = medicalTeamId;
        this.ambulanceName = ambulanceName;
        this.medicalTeamName = medicalTeamName;
    }

    public int getEmergencyId() { return emergencyId; }
    public int getAmbulanceId() { return ambulanceId; }
    public int getMedicalTeamId() { return medicalTeamId; }
    public String getAmbulanceName() { return ambulanceName; }
    public String getMedicalTeamName() { return medicalTeamName; }

    @Override
    public String toString() {
        return "RecursosAsignados{emergencia=" + emergencyId
            + ", ambulancia=" + ambulanceName + "(#" + ambulanceId + ")"
            + ", equipoMedico=" + medicalTeamName + "(#" + medicalTeamId + ")" + "}";
    }
}

