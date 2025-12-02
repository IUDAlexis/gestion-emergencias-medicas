package org.iudigital.emergencies;

public class Localization {

    public static String statusToSpanish(EmergencyStatus s) {
        if (s == null) return "";
        switch (s) {
            case RECEIVED: return "RECIBIDO";
            case TRIAGED: return "TRIADO";
            case RESOURCES_ASSIGNED: return "RECURSOS ASIGNADOS";
            case IN_PROGRESS: return "EN PROGRESO";
            case TRANSPORTING: return "EN TRASLADO";
            case COMPLETED: return "COMPLETADO";
            case CANCELED: return "CANCELADO";
            default: return s.name();
        }
    }

    public static String severityToSpanish(EmergencySeverity sev) {
        if (sev == null) return "";
        switch (sev) {
            case CRITICAL: return "CRÍTICO";
            case SERIOUS: return "GRAVE";
            case MODERATE: return "MODERADO";
            case MINOR: return "LEVE";
            default: return sev.name();
        }
    }

    public static String eventTypeToSpanish(EventType t) {
        if (t == null) return "";
        switch (t) {
            case NEW_EMERGENCY: return "NUEVA EMERGENCIA";
            case TRIAGED: return "TRIAGE COMPLETADO";
            case RESOURCES_ASSIGNED: return "RECURSOS ASIGNADOS";
            case IN_PROGRESS: return "EN PROGRESO";
            case TRANSPORTING: return "EN TRASLADO";
            case COMPLETED: return "COMPLETADO";
            case EMERGENCY_CANCELED: return "EMERGENCIA CANCELADA";
            case RESOURCE_OFFLINE: return "RECURSO OFFLINE";
            case RESOURCE_RECOVER: return "RECURSO RECUPERADO";
            default: return t.name();
        }
    }

    public static String resourceStatusToSpanish(ResourceStatus s) {
        if (s == null) return "";
        switch (s) {
            case AVAILABLE: return "DISPONIBLE";
            case RESERVED: return "RESERVADO";
            case EN_ROUTE: return "EN CAMINO";
            case BUSY: return "OCUPADO";
            case OFFLINE: return "OFFLINE";
            default: return s.name();
        }
    }

    public static String resourceTypeToSpanish(ResourceType t) {
        if (t == null) return "";
        switch (t) {
            case AMBULANCE: return "Ambulancia";
            case MEDICAL_TEAM: return "Equipo Médico";
            default: return t.name();
        }
    }
}

