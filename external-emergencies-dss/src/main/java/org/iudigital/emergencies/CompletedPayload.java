package org.iudigital.emergencies;

public class CompletedPayload {
    private final Emergency emergency;
    private final long responseMs;

    public CompletedPayload(Emergency emergency, long responseMs) {
        this.emergency = emergency;
        this.responseMs = responseMs;
    }

    public Emergency getEmergency() { return emergency; }
    public long getResponseMs() { return responseMs; }

    @Override
    public String toString() {
        return "Completado{emergencia=" + (emergency != null ? emergency.getId() : -1) + ", tiempoRespuestaMs=" + responseMs + "}";
    }
}

