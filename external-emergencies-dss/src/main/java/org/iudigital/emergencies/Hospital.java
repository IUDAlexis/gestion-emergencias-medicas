package org.iudigital.emergencies;

public class Hospital implements EventListener {
    private final String name;

    public Hospital(String name) {
        this.name = name;
    }

    @Override
    public void onEvent(Event e) {
        if (e == null) return;
        try {
            if (e.getType() == EventType.TRANSPORTING) {
                Object p = e.getPayload();
                if (p instanceof Emergency) {
                    Emergency em = (Emergency) p;
                    
                    System.out.println("[HOSPITAL:" + name + "] Paciente en traslado recibido - Emergencia ID: " + em.getId());
                }
            }
            
            if (e.getType() == EventType.COMPLETED) {
                Object p = e.getPayload();
                if (p instanceof CompletedPayload) {
                    CompletedPayload cp = (CompletedPayload) p;
                    System.out.println("[HOSPITAL:" + name + "] Emergencia completada ID=" + cp.getEmergency().getId() + ", respMs=" + cp.getResponseMs());
                }
            }
        } catch (Exception ex) {
            
        }
    }
}

