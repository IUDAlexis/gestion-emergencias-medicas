
package org.iudigital.emergencies;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Scanner;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.concurrent.Semaphore;

public class EmergencyManagementSystem {

    private static final int NUM_OPERATORS = 3;
    private static final int NUM_DISPATCHERS = 2;
    private static final int NUM_AMBULANCES = 5;
    private static final int NUM_MEDICAL_TEAMS = 7;

    private final AtomicInteger emergencyIdCounter = new AtomicInteger(1);
    private final AtomicInteger totalEmergencies = new AtomicInteger(0);
    private final AtomicInteger completedEmergencies = new AtomicInteger(0);
    private final AtomicLong totalResponseTimeMs = new AtomicLong(0);

    private final List<SystemListener> listeners = new CopyOnWriteArrayList<>();
    private final EventBus eventBus = EventBus.getInstance();

    
    private final BlockingQueue<Emergency> incomingCalls = new LinkedBlockingQueue<>();
    private final PriorityBlockingQueue<Emergency> prioritizedCalls;
    private final ConcurrentHashMap<Integer, Resource> resources = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, Emergency> activeEmergencies = new ConcurrentHashMap<>();

    private final ExecutorService operatorPool;
    private final ExecutorService dispatcherPool;
    private final ScheduledExecutorService monitoringService;
    private final ExecutorService attentionPool;
    private final Semaphore ambulanceSemaphore;
    private final Semaphore teamSemaphore;

    private volatile boolean autoSimulationEnabled = false;
    private Thread simulatorThread;

    public EmergencyManagementSystem() {
        this.operatorPool = Executors.newFixedThreadPool(NUM_OPERATORS);
        this.dispatcherPool = Executors.newFixedThreadPool(NUM_DISPATCHERS);
        this.monitoringService = Executors.newScheduledThreadPool(1);
        this.attentionPool = Executors.newCachedThreadPool();
        this.ambulanceSemaphore = new Semaphore(NUM_AMBULANCES);
        this.teamSemaphore = new Semaphore(NUM_MEDICAL_TEAMS);
        initializeResources();
        
        java.util.Comparator<Emergency> comparator = (a, b) -> {
            double sa = Prioritizer.computeScore(a, this::estimateEtaMinutes);
            double sb = Prioritizer.computeScore(b, this::estimateEtaMinutes);
            int cmp = Double.compare(sb, sa); 
            if (cmp != 0) return cmp;
            return a.getCreatedAt().compareTo(b.getCreatedAt());
        };
        this.prioritizedCalls = new PriorityBlockingQueue<>(11, comparator);
        
        monitoringService.scheduleAtFixedRate(this::simulateResourceFaults, 10, 10, TimeUnit.SECONDS);

        
        try {
            Hospital hosp = new Hospital("Hospital Central");
            eventBus.subscribe(hosp);
        } catch (Exception ex) {
            
        }
    }

    
    public EventBus getEventBus() { return eventBus; }

    public void addListener(SystemListener l) { listeners.add(l); }
    public void removeListener(SystemListener l) { listeners.remove(l); }

    private void notifyLog(String msg) {
        log(msg);
        for (SystemListener l : listeners) l.onLog(msg);
    }

    private void notifyStateChange() {
        for (SystemListener l : listeners) l.onStateChange();
        
        notifyStats();
    }

    private void notifyStats() {
        double avg = getAverageResponseTimeMs();
        for (SystemListener l : listeners) l.onStatsUpdate(totalEmergencies.get(), completedEmergencies.get(), avg);
    }

    public double getAverageResponseTimeMs() {
        long completed = completedEmergencies.get();
        if (completed == 0) return 0.0;
        return (double) totalResponseTimeMs.get() / (double) completed;
    }

    
    public int getAvailableAmbulancePermits() { return ambulanceSemaphore.availablePermits(); }
    public int getAvailableMedicalTeamPermits() { return teamSemaphore.availablePermits(); }
    public int getTotalAmbulances() { return (int) resources.values().stream().filter(r -> r.getType() == ResourceType.AMBULANCE).count(); }
    public int getTotalMedicalTeams() { return (int) resources.values().stream().filter(r -> r.getType() == ResourceType.MEDICAL_TEAM).count(); }

    private void simulateResourceFaults() {
        try {
            
            List<Resource> resourceList = resources.values().stream().collect(Collectors.toList());
            if (resourceList.isEmpty()) return;
            Resource r = resourceList.get(new Random().nextInt(resourceList.size()));
            if (r.getStatus() != ResourceStatus.OFFLINE) {
                if (r.trySetStatus(r.getStatus(), ResourceStatus.OFFLINE)) {
                    notifyLog("[FALLO] Recurso " + r.getName() + " puesto OFFLINE para simulación");
                    eventBus.publish(new Event(EventType.RESOURCE_OFFLINE, "Monitor", r));

                    
                    for (Emergency em : activeEmergencies.values()) {
                        if (em.getAssignedAmbulanced() == r.getId() || em.getAssignedMedicalTeam() == r.getId()) {
                            em.setStatus(EmergencyStatus.CANCELED);
                            activeEmergencies.remove(em.getId());
                            notifyLog("Emergencia ID: " + em.getId() + " CANCELADA por fallo de recurso: " + r.getName());
                            eventBus.publish(new Event(EventType.EMERGENCY_CANCELED, "Monitor", em));

                            
                            int ambId = em.getAssignedAmbulanced();
                            int teamId = em.getAssignedMedicalTeam();
                            if (ambId >= 0 && resources.containsKey(ambId)) {
                                Resource amb = resources.get(ambId);
                                if (amb.getStatus() != ResourceStatus.OFFLINE) amb.setStatus(ResourceStatus.AVAILABLE);
                                try { ambulanceSemaphore.release(); } catch (Exception ignore) {}
                            }
                            if (teamId >= 0 && resources.containsKey(teamId)) {
                                Resource team = resources.get(teamId);
                                if (team.getStatus() != ResourceStatus.OFFLINE) team.setStatus(ResourceStatus.AVAILABLE);
                                try { teamSemaphore.release(); } catch (Exception ignore) {}
                            }
                            notifyStateChange();
                        }
                    }

                    
                    monitoringService.schedule(() -> {
                        r.setStatus(ResourceStatus.AVAILABLE);
                        notifyLog("[RECUPERADO] Recurso " + r.getName() + " volverá a DISPONIBLE");
                        eventBus.publish(new Event(EventType.RESOURCE_RECOVER, "Monitor", r));
                        notifyStateChange();
                    }, 5 + new Random().nextInt(6), TimeUnit.SECONDS);
                    notifyStateChange();
                }
            }
        } catch (Exception ex) {
            
        }
    }

    
    public void startService() {
        for (int i = 0; i < NUM_OPERATORS; i++) {
            operatorPool.submit(new EmergencyOperator(i + 1));
        }

        for (int i = 0; i < NUM_DISPATCHERS; i++) {
            dispatcherPool.submit(new EmergencyDispatcher(i + 1));
        }

        monitoringService.scheduleAtFixedRate(this::displaySystemStatus, 0, 5, TimeUnit.SECONDS);
    }

    public void submitEmergency(EmergencySeverity severity, String location, String description, int distanceKm) {
        Emergency emergency = new Emergency(emergencyIdCounter.getAndIncrement(), severity, location, description, distanceKm);
        try {
            incomingCalls.put(emergency);
            totalEmergencies.incrementAndGet();
            log("Nueva emergencia recibida vía GUI: " + emergency);
            
            eventBus.publish(new Event(EventType.NEW_EMERGENCY, "GUI", emergency));
            notifyStateChange();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public void enableAutoSimulation() {
        startEmergencySimulator();
    }

    public void disableAutoSimulation() {
        stopEmergencySimulator();
    }

    public boolean isAutoSimulationEnabled() { return autoSimulationEnabled; }

    
    public BlockingQueue<Emergency> getIncomingCallsQueue() { return incomingCalls; }
    public PriorityBlockingQueue<Emergency> getPrioritizedCallsQueue() { return prioritizedCalls; }
    public Map<Integer, Resource> getResourcesSnapshot() { return new HashMap<>(resources); }
    public Map<Integer, Emergency> getActiveEmergenciesSnapshot() { return new HashMap<>(activeEmergencies); }
    public int getTotalEmergenciesCount() { return totalEmergencies.get(); }
    public int getCompletedEmergenciesCount() { return completedEmergencies.get(); }
    public Emergency findEmergencyById(int id) {
        Emergency e = activeEmergencies.get(id);
        if (e != null) return e;
        
        for (Emergency p : prioritizedCalls) if (p.getId() == id) return p;
        
        for (Emergency q : incomingCalls) if (q.getId() == id) return q;
        return null;
    }

    private void initializeResources() {
        for (int i = 0; i <= NUM_AMBULANCES; i++) {
            resources.put(i, new Resource(i, ResourceType.AMBULANCE, "Ambulancia" + i));
        }

        for (int i = NUM_AMBULANCES; i <= NUM_AMBULANCES + NUM_MEDICAL_TEAMS; i++) {
            resources.put(i, new Resource(i, ResourceType.MEDICAL_TEAM, "Equipo Médico " + (i - NUM_AMBULANCES)));
        }
    }

    public void start() {
        for (int i = 0; i < NUM_OPERATORS; i++) {
            operatorPool.submit(new EmergencyOperator(i + 1));
        }

        for (int i = 0; i < NUM_DISPATCHERS; i++) {
            dispatcherPool.submit(new EmergencyDispatcher(i + 1));
        }

        monitoringService.scheduleAtFixedRate(this::displaySystemStatus, 0, 5, TimeUnit.SECONDS);

        startUserInterface();
    }

    private void startUserInterface() {

        Thread uiThread = new Thread(() -> {
            Scanner scanner = new Scanner(System.in);

            System.out.println("\n=== SISTEMA DE GESTIÓN DE EMERGENCIAS ===");
            System.out.println("Comandos disponibles:");
            System.out.println("1 - Reportar nueva emergencia manualmente");
            System.out.println("2 - Activar/Desactivar simulación automática");
            System.out.println("3 - Ver estado del sistema");
            System.out.println("exit - Salir del sistema");
            System.out.println("========================================\n");

            while (!Thread.currentThread().isInterrupted()) {
                try {
                    System.out.print("Ingrese comando: ");
                    String input = scanner.nextLine().trim();

                    switch (input) {
                        case "1":
                            reportManualEmergency(scanner);
                            break;
                        case "2":
                            toggleAutoSimulation();
                            break;
                        case "3":
                            displaySystemStatus();
                            break;
                        case "exit":
                            shutdown();
                            return;
                        default:
                            System.out.println("Comando no reconocido. Use 1, 2, 3 o 'exit'");
                    }
                } catch (Exception e) {
                    System.out.println("Error: " + e.getMessage());
                }
            }
        });

        uiThread.setDaemon(false);
        uiThread.start();
    }

    private void reportManualEmergency(Scanner scanner) {
        try {
            System.out.println("\n=== REPORTAR NUEVA EMERGENCIA ===");

            
            System.out.print("Ubicación: ");
            String location = scanner.nextLine().trim();

            
            System.out.print("Descripción del incidente: ");
            String description = scanner.nextLine().trim();

            
            System.out.println("Severidad:");
            System.out.println("1 - CRÍTICA (riesgo inmediato de vida)");
            System.out.println("2 - GRAVE (potencialmente mortal)");
            System.out.println("3 - MODERADA (requiere atención médica)");
            System.out.println("4 - MENOR (no urgente)");
            System.out.print("Seleccione severidad (1-4): ");

            int severityChoice = Integer.parseInt(scanner.nextLine().trim());
            EmergencySeverity severity;

            switch (severityChoice) {
                case 1: severity = EmergencySeverity.CRITICAL; break;
                case 2: severity = EmergencySeverity.SERIOUS; break;
                case 3: severity = EmergencySeverity.MODERATE; break;
                case 4: severity = EmergencySeverity.MINOR; break;
                default:
                    System.out.println("Opción inválida. Asignando severidad MODERADA por defecto.");
                    severity = EmergencySeverity.MODERATE;
            }

            

                System.out.print("Distancia estimada en km (0-100): ");
                int distance = Integer.parseInt(scanner.nextLine().trim());
                if (distance < 0) distance = 0;

                Emergency emergency = new Emergency(
                    emergencyIdCounter.getAndIncrement(),
                    severity,
                    location,
                    description,
                    distance
                );

                incomingCalls.put(emergency);
                totalEmergencies.incrementAndGet();

            System.out.println("✓ Emergencia reportada exitosamente:");
            System.out.println("  ID: " + emergency.getId());
            System.out.println("  Severidad: " + org.iudigital.emergencies.Localization.severityToSpanish(emergency.getSeverity()));
            System.out.println("  Ubicación: " + emergency.getLocation());
            System.out.println("  Descripción: " + emergency.getDescription());
            System.out.println("================================\n");

            notifyLog("Nueva emergencia MANUAL recibida: " + emergency);

        } catch (NumberFormatException e) {
            System.out.println("Error: Debe ingresar un número válido para la severidad.");
        } catch (Exception e) {
            System.out.println("Error al reportar emergencia: " + e.getMessage());
        }
    }

    private void toggleAutoSimulation() {
        if (autoSimulationEnabled) {
            stopEmergencySimulator();
            System.out.println("✓ Simulación automática DESACTIVADA");
        } else {
            startEmergencySimulator();
            System.out.println("✓ Simulación automática ACTIVADA");
        }
    }

    private void displaySystemStatus() {
        System.out.println("\n=================== ESTADO DEL SISTEMA DE EMERGENCIAS ===================");
        System.out.println("Hora actual: " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
        System.out.println("Simulación automática: " + (autoSimulationEnabled ? "ACTIVADA" : "DESACTIVADA"));
        System.out.println("Total emergencias recibidas: " + totalEmergencies.get());
        System.out.println("Emergencias completadas: " + completedEmergencies.get());
        System.out.println("Emergencias en cola de priorización: " + prioritizedCalls.size());
        System.out.println("Emergencias activas: " + activeEmergencies.size());

        System.out.println("\nESTADO DE RECURSOS:");
        Map<ResourceStatus, Integer> ambulanceStatusCount = new HashMap<>();
        Map<ResourceStatus, Integer> teamStatusCount = new HashMap<>();

        for (Resource resource : resources.values()) {
            if (resource.getType() == ResourceType.AMBULANCE) {
                ambulanceStatusCount.put(resource.getStatus(),
                        ambulanceStatusCount.getOrDefault(resource.getStatus(), 0) + 1);
            } else {
                teamStatusCount.put(resource.getStatus(),
                        teamStatusCount.getOrDefault(resource.getStatus(), 0) + 1);
            }
        }

        System.out.println("Ambulancias - Disponibles: " +
                ambulanceStatusCount.getOrDefault(ResourceStatus.AVAILABLE, 0) +
                ", En camino: " +
                ambulanceStatusCount.getOrDefault(ResourceStatus.EN_ROUTE, 0) +
                ", Ocupadas: " +
                ambulanceStatusCount.getOrDefault(ResourceStatus.BUSY, 0));

        System.out.println("Equipos Médicos - Disponibles: " +
                teamStatusCount.getOrDefault(ResourceStatus.AVAILABLE, 0) +
                ", En camino: " +
                teamStatusCount.getOrDefault(ResourceStatus.EN_ROUTE, 0) +
                ", Ocupados: " +
                teamStatusCount.getOrDefault(ResourceStatus.BUSY, 0));

        if (!activeEmergencies.isEmpty()) {
            System.out.println("\nEMERGENCIAS ACTIVAS:");
            activeEmergencies.forEach((id, emergency) -> {
                System.out.println("ID: " + id +
                        " | Gravedad: " + org.iudigital.emergencies.Localization.severityToSpanish(emergency.getSeverity()) +
                        " | Estado: " + org.iudigital.emergencies.Localization.statusToSpanish(emergency.getStatus()) +
                        " | Ubicación: " + emergency.getLocation() +
                        " | Tiempo: " + emergency.getElapsedTimeInMinutes() + " min");
            });
        }
        System.out.println("=====================================================================\n");
    }

    

    private void startEmergencySimulator() {
        if (autoSimulationEnabled) return;

        autoSimulationEnabled = true;
        simulatorThread = new Thread(() -> {
            Random random = new Random();
            String[] locations = {"Centro", "Norte", "Sur", "Este", "Oeste", "Noreste", "Sureste", "Noroeste", "Suroeste"};
            String[] descriptions = {
                    "Accidente de tráfico",
                    "Infarto",
                    "Caída",
                    "Incendio",
                    "Parto prematuro",
                    "Intoxicación",
                    "Herida por arma blanca",
                    "Crisis respiratoria",
                    "Desmayo",
                    "Quemadura"
            };

            try {
                while (autoSimulationEnabled && !Thread.currentThread().isInterrupted()) {
                    
                    EmergencySeverity severity = EmergencySeverity.values()[random.nextInt(EmergencySeverity.values().length)];
                    String location = locations[random.nextInt(locations.length)];
                    String description = descriptions[random.nextInt(descriptions.length)];

                        int distance = random.nextInt(51); 
                        Emergency emergency = new Emergency(
                            emergencyIdCounter.getAndIncrement(),
                            severity,
                            location,
                            description,
                            distance
                        );

                    
                    incomingCalls.put(emergency);
                    totalEmergencies.incrementAndGet();

                    log("Nueva emergencia AUTOMÁTICA recibida: " + emergency);
                    eventBus.publish(new Event(EventType.NEW_EMERGENCY, "SIMULATOR", emergency));

                    
                    Thread.sleep(3000 + random.nextInt(12000));
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        simulatorThread.setDaemon(true);
        simulatorThread.start();
    }

    private void stopEmergencySimulator() {
        autoSimulationEnabled = false;
        if (simulatorThread != null) {
            simulatorThread.interrupt();
        }
    }

    public class EmergencyOperator implements Runnable{

        private final int operatorId;

        public EmergencyOperator(int operatorId) {
            this.operatorId = operatorId;
        }

        @Override
        public void run() {
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    
                    Emergency emergency = incomingCalls.take();

                    log("Operador " + operatorId + " procesando emergencia ID: " + emergency.getId());

                    
                    Thread.sleep(1000 + new Random().nextInt(2000));

                    
                    emergency.setStatus(EmergencyStatus.TRIAGED);
                    prioritizedCalls.put(emergency);
                        log("Operador " + operatorId + " completó el triage de emergencia ID: " + emergency.getId() +
                            " | Severidad: " + org.iudigital.emergencies.Localization.severityToSpanish(emergency.getSeverity()));
                        eventBus.publish(new Event(EventType.TRIAGED, "Operator-" + operatorId, emergency));
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public class EmergencyDispatcher implements Runnable {

        private final int dispatcherId;

        public EmergencyDispatcher(int dispatcherId) {
            this.dispatcherId = dispatcherId;
        }

        @Override
        public void run() {
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    
                    Emergency emergency = prioritizedCalls.take();

                    log("Despachador " + dispatcherId + " gestionando emergencia ID: " + emergency.getId());

                    
                    boolean gotAmb = false;
                    boolean gotTeam = false;
                    try {
                        
                        gotAmb = ambulanceSemaphore.tryAcquire(2000, TimeUnit.MILLISECONDS);
                        gotTeam = teamSemaphore.tryAcquire(2000, TimeUnit.MILLISECONDS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        
                        emergency.incrementWaitTime();
                        prioritizedCalls.put(emergency);
                        continue;
                    }

                    if (!gotAmb || !gotTeam) {
                        if (gotAmb) ambulanceSemaphore.release();
                        if (gotTeam) teamSemaphore.release();
                        log("Recursos insuficientes (semaforos). Recolocando emergencia ID: " + emergency.getId());
                        emergency.incrementWaitTime();
                        prioritizedCalls.put(emergency);
                        Thread.sleep(500);
                        continue;
                    }

                    
                    Resource ambulance = findAvailableResource(ResourceType.AMBULANCE);
                    Resource medicalTeam = findAvailableResource(ResourceType.MEDICAL_TEAM);

                    if (ambulance == null || medicalTeam == null) {
                        
                        if (ambulance == null) ambulanceSemaphore.release();
                        if (medicalTeam == null) teamSemaphore.release();
                        log("Recursos no concretos disponibles. Recolocando emergencia ID: " + emergency.getId());
                        emergency.incrementWaitTime();
                        prioritizedCalls.put(emergency);
                        Thread.sleep(500);
                        continue;
                    }

                    
                    Resource first = ambulance.getId() < medicalTeam.getId() ? ambulance : medicalTeam;
                    Resource second = ambulance.getId() < medicalTeam.getId() ? medicalTeam : ambulance;
                    first.lock();
                    second.lock();
                    try {
                        ambulance.setStatus(ResourceStatus.EN_ROUTE);
                        medicalTeam.setStatus(ResourceStatus.EN_ROUTE);

                        emergency.setStatus(EmergencyStatus.RESOURCES_ASSIGNED);
                        emergency.assignResources(ambulance.getId(), medicalTeam.getId());

                        activeEmergencies.put(emergency.getId(), emergency);
                    } finally {
                        
                        second.unlock();
                        first.unlock();
                    }

                    notifyStateChange();
                        notifyLog("Despachador " + dispatcherId + " asignó recursos a emergencia ID: " + emergency.getId() +
                            " | Ambulancia: " + ambulance.getName() +
                            " | Equipo Médico: " + medicalTeam.getName());
                        
                        ResourcesAssignedPayload rap = new ResourcesAssignedPayload(
                            emergency.getId(), ambulance.getId(), medicalTeam.getId(), ambulance.getName(), medicalTeam.getName());
                        eventBus.publish(new Event(EventType.RESOURCES_ASSIGNED, "Dispatcher-" + dispatcherId, rap));

                    log("Despachador " + dispatcherId + " asignó recursos a emergencia ID: " + emergency.getId() +
                            " | Ambulancia: " + ambulance.getName() +
                            " | Equipo Médico: " + medicalTeam.getName());

                    
                    startEmergencyAttention(emergency, ambulance, medicalTeam);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

            private Resource findAvailableResource (ResourceType type){
                for (Resource resource : resources.values()) {
                    if (resource.getType() != type) continue;
                    
                    if (!resource.tryLock(50)) continue;
                    try {
                        if (resource.getStatus() == ResourceStatus.AVAILABLE) {
                            if (resource.trySetStatus(ResourceStatus.AVAILABLE, ResourceStatus.RESERVED)) {
                                return resource;
                            }
                        }
                    } finally {
                        
                        
                        if (resource.getStatus() != ResourceStatus.RESERVED) resource.unlock();
                    }
                }
                return null; 
            }

            private void startEmergencyAttention (Emergency emergency, Resource ambulance, Resource medicalTeam){
                attentionPool.submit(() -> {
                    try {
                        int travelTime = 2000 + new Random().nextInt(5000);
                        Thread.sleep(travelTime);

                        
                        Resource firstB = ambulance.getId() < medicalTeam.getId() ? ambulance : medicalTeam;
                        Resource secondB = ambulance.getId() < medicalTeam.getId() ? medicalTeam : ambulance;
                        firstB.lock();
                        secondB.lock();
                        try {
                            ambulance.setStatus(ResourceStatus.BUSY);
                            medicalTeam.setStatus(ResourceStatus.BUSY);
                            emergency.setStatus(EmergencyStatus.IN_PROGRESS);
                            eventBus.publish(new Event(EventType.IN_PROGRESS, "AttentionPool",
                                    new java.util.HashMap<String,Object>() {{ put("emergency", emergency); put("ambulance", ambulance); put("medicalTeam", medicalTeam); }}));
                        } finally {
                            secondB.unlock();
                            firstB.unlock();
                        }

                        log("Recursos llegaron al lugar de emergencia ID: " + emergency.getId() +
                                " | Ubicación: " + emergency.getLocation());

                        int attentionTime;
                        switch (emergency.getSeverity()) {
                            case CRITICAL: attentionTime = 4000 + new Random().nextInt(3000); break;
                            case SERIOUS: attentionTime = 3000 + new Random().nextInt(3000); break;
                            case MODERATE: attentionTime = 2000 + new Random().nextInt(3000); break;
                            default: attentionTime = 1000 + new Random().nextInt(2000);
                        }
                        Thread.sleep(attentionTime);

                        if (emergency.getSeverity() == EmergencySeverity.CRITICAL ||
                                emergency.getSeverity() == EmergencySeverity.SERIOUS) {

                            emergency.setStatus(EmergencyStatus.TRANSPORTING);
                            eventBus.publish(new Event(EventType.TRANSPORTING, "AttentionPool", emergency));
                            log("Trasladando paciente de emergencia ID: " + emergency.getId() + " al hospital");

                            Thread.sleep(2000 + new Random().nextInt(3000));
                        }

                        
                        Resource firstC = ambulance.getId() < medicalTeam.getId() ? ambulance : medicalTeam;
                        Resource secondC = ambulance.getId() < medicalTeam.getId() ? medicalTeam : ambulance;
                        firstC.lock();
                        secondC.lock();
                        try {
                            emergency.setStatus(EmergencyStatus.COMPLETED);
                            activeEmergencies.remove(emergency.getId());
                            completedEmergencies.incrementAndGet();
                            
                            long respMs = java.time.Duration.between(emergency.getCreatedAt(), java.time.LocalDateTime.now()).toMillis();
                            totalResponseTimeMs.addAndGet(respMs);

                            ambulance.setStatus(ResourceStatus.AVAILABLE);
                            medicalTeam.setStatus(ResourceStatus.AVAILABLE);
                                notifyLog("Emergencia ID: " + emergency.getId() + " completada en " + respMs + " ms");
                                CompletedPayload cp = new CompletedPayload(emergency, respMs);
                                eventBus.publish(new Event(EventType.COMPLETED, "AttentionPool", cp));
                            notifyStateChange();
                        } finally {
                            secondC.unlock();
                            firstC.unlock();
                        }

                        
                        try { ambulanceSemaphore.release(); } catch (Exception ignore) {}
                        try { teamSemaphore.release(); } catch (Exception ignore) {}

                        log("Emergencia ID: " + emergency.getId() + " completada. Recursos liberados.");

                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
            }
        }

    private void log(String message) {
        System.out.println("[" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) + "] " + message);
    }

        
        private java.util.Optional<Double> estimateEtaMinutes(Emergency e) {
        boolean anyAmbAvailable = resources.values().stream()
            .anyMatch(r -> r.getType() == ResourceType.AMBULANCE && r.getStatus() == ResourceStatus.AVAILABLE);
        boolean anyTeamAvailable = resources.values().stream()
            .anyMatch(r -> r.getType() == ResourceType.MEDICAL_TEAM && r.getStatus() == ResourceStatus.AVAILABLE);
        if (!anyAmbAvailable || !anyTeamAvailable) return java.util.Optional.empty();
        
        double eta = (double) e.getDistanceKm();
        return java.util.Optional.of(eta);
        }

    private void shutdown() {
        System.out.println("Cerrando sistema de emergencias...");
        autoSimulationEnabled = false;

        operatorPool.shutdown();
        dispatcherPool.shutdown();
        attentionPool.shutdown();
        monitoringService.shutdown();

        if (simulatorThread != null) {
            simulatorThread.interrupt();
        }

        System.out.println("Sistema cerrado exitosamente.");
        System.exit(0);
    }
}

