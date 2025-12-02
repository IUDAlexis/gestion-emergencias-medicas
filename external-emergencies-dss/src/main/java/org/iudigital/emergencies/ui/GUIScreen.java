package org.iudigital.emergencies.ui;

import org.iudigital.emergencies.EmergencyManagementSystem;
import org.iudigital.emergencies.Resource;
import org.iudigital.emergencies.Emergency;
import org.iudigital.emergencies.EmergencyStatus;
import org.iudigital.emergencies.EmergencySeverity;
import org.iudigital.emergencies.ResourceStatus;
import org.iudigital.emergencies.ResourceType;
import org.iudigital.emergencies.SystemListener;
import org.iudigital.emergencies.Event;
import org.iudigital.emergencies.EventBus;
import org.iudigital.emergencies.EventListener;
import org.iudigital.emergencies.EventType;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import java.awt.*;
import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class GUIScreen extends JFrame implements SystemListener {
    private final EmergencyManagementSystem system;
    private final JTextArea statusArea = new JTextArea();
    
    private final List<LogEntry> allLogs = new ArrayList<>();
    private final DefaultTableModel tableModel = new DefaultTableModel(new String[]{"Hora", "Nivel", "Fuente", "Mensaje"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable logTable = new JTable(tableModel);
    
    private final DefaultTableModel emergModel = new DefaultTableModel(new String[]{"ID", "Severidad", "Ubicación", "Dist (km)", "Estado", "Prioridad", "Espera (min)"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable emergTable = new JTable(emergModel);
    private final ScheduledExecutorService updater = Executors.newSingleThreadScheduledExecutor();
    private EventListener eventBusListener;
    private JComboBox<String> filterCombo;
    private JTextField searchField;
    
    private final List<EventEntry> allEvents = new ArrayList<>();
    private final DefaultTableModel eventsModel = new DefaultTableModel(new String[]{"Hora", "Tipo", "Fuente", "Detalle"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable eventsTable = new JTable(eventsModel);
    private JComboBox<String> evtFilterCombo;
    private JTextField evtSearchField;
    
    private JLabel lblAmbPermits;
    private JLabel lblTeamPermits;
    private JLabel lblResourcesLocked;
    
    
    private final DefaultTableModel resourceModel = new DefaultTableModel(new String[]{"ID", "Tipo", "Estado", "Nombre"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable resourceTable = new JTable(resourceModel);
    private JLabel lblMonTotal;
    private JLabel lblMonActive;
    private volatile boolean paused = false;

    public GUIScreen(EmergencyManagementSystem system, boolean startService) {
        super("Gestión de Emergencias - Visor");
        this.system = system;
        setSize(1000, 600);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        system.addListener(this);
        if (startService) system.startService();

        
        eventBusListener = new EventListener() {
            @Override
            public void onEvent(Event e) {
                SwingUtilities.invokeLater(() -> {
                    String evtLabel = e.getType() != null ? org.iudigital.emergencies.Localization.eventTypeToSpanish(e.getType()) : "DESCONOCIDO";
                    addLog("EVENT", e.getSource(), evtLabel + (e.getPayload() != null ? " -> " + e.getPayload().toString() : ""));
                    addEvent(e);
                    refreshViews();
                });
            }
        };
        try { system.getEventBus().subscribe(eventBusListener); } catch (Exception ex) {}

        initUI();
        updater.scheduleAtFixedRate(this::refreshViews, 0, 1, TimeUnit.SECONDS);
    }

    private void initUI() {
        setLayout(new BorderLayout());

        JPanel top = new JPanel(new BorderLayout());
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton btnToggle = new JButton("Activar/Desactivar simulación");
        btnToggle.addActionListener(e -> {
            if (system.isAutoSimulationEnabled()) { system.disableAutoSimulation(); addLog("INFO", "Sistema", "Simulación DESACTIVADA"); }
            else { system.enableAutoSimulation(); addLog("INFO", "Sistema", "Simulación ACTIVADA"); }
        });
        controls.add(btnToggle);

        
        filterCombo = new JComboBox<>(new String[]{"TODOS", "INFO", "WARNING", "ERROR"});
        
        controls.add(filterCombo);
        filterCombo.setVisible(false);
        
        

        JPanel rightControls = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton btnExport = new JButton("Exportar registros (.csv)");
        btnExport.addActionListener(a -> exportLogs());
        rightControls.add(btnExport);
        JButton btnClear = new JButton("Limpiar");
        btnClear.addActionListener(a -> { allLogs.clear(); refreshLogTable(); });
        rightControls.add(btnClear);
        
        rightControls.setVisible(false);

        top.add(controls, BorderLayout.WEST);
        top.add(rightControls, BorderLayout.EAST);

        
        JPanel metrics = new JPanel(new BorderLayout());
        JPanel leftMetrics = new JPanel(new FlowLayout(FlowLayout.LEFT));
        lblAmbPermits = new JLabel("Ambulancias libres: -");
        lblTeamPermits = new JLabel("Equipos libres: -");
        lblResourcesLocked = new JLabel("Recursos ocupados/reservados: -");
        leftMetrics.add(lblAmbPermits); leftMetrics.add(new JLabel("  "));
        leftMetrics.add(lblTeamPermits); leftMetrics.add(new JLabel("  "));
        leftMetrics.add(lblResourcesLocked);

        metrics.add(leftMetrics, BorderLayout.WEST);
        top.add(metrics, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);

        statusArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        statusArea.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        statusArea.setEditable(false);
        statusArea.setBackground(new Color(0xFAFAFA));

        
        JSplitPane leftSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT);
        JScrollPane statusScroll = new JScrollPane(statusArea);
        leftSplit.setTopComponent(statusScroll);

        emergTable.setFillsViewportHeight(true);
        emergTable.setAutoCreateRowSorter(true);
        emergTable.setDefaultRenderer(Object.class, new EmergencyRowRenderer());
        JScrollPane emergScroll = new JScrollPane(emergTable);
        leftSplit.setBottomComponent(emergScroll);
        leftSplit.setDividerLocation(220);

        split.setLeftComponent(leftSplit);

        JPanel right = new JPanel(new BorderLayout());

        
        JTabbedPane tabbed = new JTabbedPane();

        
        JPanel monPanel = new JPanel(new BorderLayout());
        JPanel monTop = new JPanel(new FlowLayout(FlowLayout.LEFT));
        lblMonTotal = new JLabel("Total: -");
        lblMonActive = new JLabel("Activas: -");
        monTop.add(lblMonTotal); monTop.add(new JLabel("  ")); monTop.add(lblMonActive);
        JButton btnPause = new JButton("Pausar Actualizaciones");
        btnPause.addActionListener(a -> {
            paused = !paused;
            btnPause.setText(paused ? "Reanudar Actualizaciones" : "Pausar Actualizaciones");
            addLog("INFO", "UI", paused ? "Actualizaciones en GUI PAUSADAS" : "Actualizaciones en GUI REANUDADAS");
        });
        monTop.add(btnPause);
        JButton btnExportResources = new JButton("Exportar Recursos (.csv)");
        btnExportResources.addActionListener(a -> exportResources());
        monTop.add(btnExportResources);
        monPanel.add(monTop, BorderLayout.NORTH);
        resourceTable.setFillsViewportHeight(true);
        resourceTable.setAutoCreateRowSorter(true);
        JScrollPane resScroll = new JScrollPane(resourceTable);
        monPanel.add(resScroll, BorderLayout.CENTER);
        tabbed.addTab("Monitoreo", monPanel);

        
        JPanel eventsPanel = new JPanel(new BorderLayout());
        JPanel eventsTop = new JPanel(new FlowLayout(FlowLayout.LEFT));
        
        String[] etypes = new String[EventType.values().length + 1];
        etypes[0] = "TODOS";
        for (int i = 0; i < EventType.values().length; i++) etypes[i + 1] = org.iudigital.emergencies.Localization.eventTypeToSpanish(EventType.values()[i]);
        evtFilterCombo = new JComboBox<>(etypes);
        eventsTop.add(new JLabel("Filtrar tipo: "));
        eventsTop.add(evtFilterCombo);
        evtSearchField = new JTextField(20);
        
        JButton btnEvtClear = new JButton("Limpiar");
        btnEvtClear.addActionListener(a -> { allEvents.clear(); refreshEventsTable(); });
        eventsTop.add(btnEvtClear);

        
        eventsTop.setVisible(false);

        eventsPanel.add(eventsTop, BorderLayout.NORTH);
        eventsTable.setFillsViewportHeight(true);
        eventsTable.setAutoCreateRowSorter(true);
        JScrollPane eventsScroll = new JScrollPane(eventsTable);
        eventsPanel.add(eventsScroll, BorderLayout.CENTER);
        
        JPanel eventsBottom = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton btnExportEvents = new JButton("Exportar Eventos (.csv)");
        btnExportEvents.addActionListener(a -> exportEvents());
        eventsBottom.add(btnExportEvents);
        eventsPanel.add(eventsBottom, BorderLayout.SOUTH);
        tabbed.addTab("Eventos", eventsPanel);

        split.setRightComponent(tabbed);
        split.setDividerLocation(650);

        add(split, BorderLayout.CENTER);

        
        JPanel legend = new JPanel(new FlowLayout(FlowLayout.LEFT));
        legend.add(new JLabel("Leyenda: "));
        legend.add(coloredLabel(" REC", new Color(0xEEEEEE)));
        legend.add(new JLabel(" Recepción "));
        legend.add(coloredLabel(" TRI", new Color(0xFFF59D)));
        legend.add(new JLabel(" Triage "));
        legend.add(coloredLabel(" ASG", new Color(0xFFCC80)));
        legend.add(new JLabel(" Asignado "));
        legend.add(coloredLabel(" ATT", new Color(0xC8E6C9)));
        legend.add(new JLabel(" En progreso "));
        legend.add(coloredLabel(" TRP", new Color(0xB2EBF2)));
        legend.add(new JLabel(" Traslado "));
        legend.add(coloredLabel(" CMP", new Color(0xBBDEFB)));
        legend.add(new JLabel(" Completado "));
        legend.add(coloredLabel(" CNL", new Color(0xFFCDD2)));
        legend.add(new JLabel(" Cancelado "));
        add(legend, BorderLayout.SOUTH);
        
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                try { system.getEventBus().unsubscribe(eventBusListener); } catch (Exception ex) {}
                updater.shutdownNow();
            }
        });
    }

    private Component coloredLabel(String text, Color bg) {
        JLabel l = new JLabel(text);
        l.setOpaque(true);
        l.setBackground(bg);
        l.setBorder(BorderFactory.createLineBorder(Color.DARK_GRAY));
        l.setPreferredSize(new Dimension(40, 18));
        return l;
    }

    private void refreshViews() {
        SwingUtilities.invokeLater(() -> {
            if (paused) return; 
            String header = "=================== ESTADO DEL SISTEMA DE EMERGENCIAS ===================\n";
            String hora = "Hora actual: " + java.time.LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) + "\n";
            String sim = "Simulación automática: " + (system.isAutoSimulationEnabled() ? "ACTIVADA" : "DESACTIVADA") + "\n";
            String total = "Total emergencias recibidas: " + system.getTotalEmergenciesCount() + "\n";
            String comp = "Emergencias completadas: " + system.getCompletedEmergenciesCount() + "\n";
            String cola = "Emergencias en cola de priorización: " + system.getPrioritizedCallsQueue().size() + "\n";
            String activas = "Emergencias activas: " + system.getActiveEmergenciesSnapshot().size() + "\n";

            Map<Integer, Resource> resources = system.getResourcesSnapshot();
            long ambAvail = resources.values().stream().filter(r -> r.getType() == ResourceType.AMBULANCE && r.getStatus() == ResourceStatus.AVAILABLE).count();
            long ambEnRoute = resources.values().stream().filter(r -> r.getType() == ResourceType.AMBULANCE && r.getStatus() == ResourceStatus.EN_ROUTE).count();
            long ambBusy = resources.values().stream().filter(r -> r.getType() == ResourceType.AMBULANCE && r.getStatus() == ResourceStatus.BUSY).count();
            long teamAvail = resources.values().stream().filter(r -> r.getType() == ResourceType.MEDICAL_TEAM && r.getStatus() == ResourceStatus.AVAILABLE).count();
            long teamEnRoute = resources.values().stream().filter(r -> r.getType() == ResourceType.MEDICAL_TEAM && r.getStatus() == ResourceStatus.EN_ROUTE).count();
            long teamBusy = resources.values().stream().filter(r -> r.getType() == ResourceType.MEDICAL_TEAM && r.getStatus() == ResourceStatus.BUSY).count();

            StringBuilder sb = new StringBuilder();
            sb.append(header).append(hora).append(sim).append(total).append(comp).append(cola).append(activas).append("\n");
            sb.append("ESTADO DE RECURSOS:\n");
            sb.append(String.format("Ambulancias - Disponibles: %d, En camino: %d, Ocupadas: %d\n", ambAvail, ambEnRoute, ambBusy));
            sb.append(String.format("Equipos Médicos - Disponibles: %d, En camino: %d, Ocupados: %d\n", teamAvail, teamEnRoute, teamBusy));
            sb.append("=====================================================================\n");

            statusArea.setText(sb.toString());

            
            int ambFree = system.getAvailableAmbulancePermits();
            int ambTotal = system.getTotalAmbulances();
            int teamFree = system.getAvailableMedicalTeamPermits();
            int teamTotal = system.getTotalMedicalTeams();
            long locked = resources.values().stream().filter(r -> r.getStatus() == ResourceStatus.RESERVED || r.getStatus() == ResourceStatus.EN_ROUTE || r.getStatus() == ResourceStatus.BUSY).count();
            lblAmbPermits.setText(String.format("Ambulancias libres: %d/%d", ambFree, ambTotal));
            lblTeamPermits.setText(String.format("Equipos libres: %d/%d", teamFree, teamTotal));
            lblResourcesLocked.setText(String.format("Recursos ocupados/reservados: %d", locked));

            
            if (lblMonTotal != null) lblMonTotal.setText("Total: " + system.getTotalEmergenciesCount());
            if (lblMonActive != null) lblMonActive.setText("Activas: " + system.getActiveEmergenciesSnapshot().size());

            
            resourceModel.setRowCount(0);
            for (Resource r : resources.values()) {
                resourceModel.addRow(new Object[]{r.getId(), org.iudigital.emergencies.Localization.resourceTypeToSpanish(r.getType()), org.iudigital.emergencies.Localization.resourceStatusToSpanish(r.getStatus()), r.getName()});
            }

            
            if (allLogs.size() > 10000) {
                int toRemove = allLogs.size() - 10000;
                for (int i = 0; i < toRemove; i++) allLogs.remove(allLogs.size() - 1);
            }
            refreshLogTable();

            
            emergModel.setRowCount(0);
            Map<Integer, Emergency> active = system.getActiveEmergenciesSnapshot();
            
            for (Emergency e : active.values()) {
                
                emergModel.addRow(new Object[]{e.getId(), org.iudigital.emergencies.Localization.severityToSpanish(e.getSeverity()), e.getLocation(), e.getDistanceKm(), e.getStatus(), e.getTotalPriority(), e.getElapsedTimeInMinutes()});
            }
            
            for (Emergency q : system.getPrioritizedCallsQueue()) {
                
                if (active.containsKey(q.getId())) continue;
                emergModel.addRow(new Object[]{q.getId(), org.iudigital.emergencies.Localization.severityToSpanish(q.getSeverity()), q.getLocation(), q.getDistanceKm(), q.getStatus(), q.getTotalPriority(), q.getElapsedTimeInMinutes()});
            }
        });
    }

    private void addLog(String level, String source, String msg) {
        SwingUtilities.invokeLater(() -> {
            LogEntry entry = new LogEntry(java.time.LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")), level, source, msg);
            allLogs.add(0, entry);
            if (allLogs.size() > 20000) allLogs.remove(allLogs.size() - 1);
            refreshLogTable();
        });
    }

    private void refreshLogTable() {
        SwingUtilities.invokeLater(() -> {
            String filter = (String) filterCombo.getSelectedItem();
            String q = (searchField != null && searchField.isVisible()) ? searchField.getText().trim().toLowerCase() : "";
            tableModel.setRowCount(0);
            for (LogEntry e : allLogs) {
                if (!"TODOS".equals(filter) && !e.level.equalsIgnoreCase(filter)) continue;
                if (!q.isEmpty() && !(e.message.toLowerCase().contains(q) || e.source.toLowerCase().contains(q))) continue;
                tableModel.addRow(new Object[]{e.time, e.level, e.source, e.message});
            }
        });
    }

    private void addEvent(Event e) {
        SwingUtilities.invokeLater(() -> {
            String time = java.time.LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
            String type = e.getType() != null ? org.iudigital.emergencies.Localization.eventTypeToSpanish(e.getType()) : "DESCONOCIDO";
            String src = e.getSource() != null ? e.getSource() : "Sistema";
            String payload = e.getPayload() != null ? e.getPayload().toString() : "";
            EventEntry en = new EventEntry(time, type, src, payload);
            allEvents.add(0, en);
            if (allEvents.size() > 10000) allEvents.remove(allEvents.size() - 1);
            refreshEventsTable();
        });
    }

    private void refreshEventsTable() {
        SwingUtilities.invokeLater(() -> {
            if (evtFilterCombo == null) return;
            String filter = (String) evtFilterCombo.getSelectedItem();
            String q = evtSearchField != null ? evtSearchField.getText().trim().toLowerCase() : "";
            eventsModel.setRowCount(0);
            for (EventEntry e : allEvents) {
                if (!"TODOS".equals(filter) && !e.type.equalsIgnoreCase(filter)) continue;
                if (!q.isEmpty() && !(e.payload.toLowerCase().contains(q) || e.source.toLowerCase().contains(q))) continue;
                eventsModel.addRow(new Object[]{e.time, e.type, e.source, e.payload});
            }
        });
    }

    private void exportLogs() {
        SwingUtilities.invokeLater(() -> {
            try (BufferedWriter bw = new BufferedWriter(new FileWriter("emergencies_log.csv", false))) {
                bw.write("hora,nivel,fuente,mensaje\n");
                for (int i = 0; i < tableModel.getRowCount(); i++) {
                    String hora = tableModel.getValueAt(i, 0).toString();
                    String nivel = tableModel.getValueAt(i, 1).toString();
                    String fuente = tableModel.getValueAt(i, 2).toString();
                    String mensaje = tableModel.getValueAt(i, 3).toString().replaceAll("\"", "'");
                    bw.write(String.format("%s,%s,%s,\"%s\"\n", hora, nivel, fuente, mensaje));
                }
                bw.flush();
                JOptionPane.showMessageDialog(this, "Logs exportados a emergencies_log.csv", "Exportado", JOptionPane.INFORMATION_MESSAGE);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, "Error exportando logs: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private void exportEvents() {
        SwingUtilities.invokeLater(() -> {
            try (BufferedWriter bw = new BufferedWriter(new FileWriter("events_export.csv", false))) {
                bw.write("hora,tipo,fuente,payload\n");
                for (int i = 0; i < eventsModel.getRowCount(); i++) {
                    String hora = eventsModel.getValueAt(i, 0).toString();
                    String tipo = eventsModel.getValueAt(i, 1).toString();
                    String fuente = eventsModel.getValueAt(i, 2).toString();
                    String payload = eventsModel.getValueAt(i, 3).toString().replaceAll("\"", "'");
                    bw.write(String.format("%s,%s,%s,\"%s\"\n", hora, tipo, fuente, payload));
                }
                bw.flush();
                JOptionPane.showMessageDialog(this, "Eventos exportados a events_export.csv", "Exportado", JOptionPane.INFORMATION_MESSAGE);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, "Error exportando events: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private void exportResources() {
        SwingUtilities.invokeLater(() -> {
            try (BufferedWriter bw = new BufferedWriter(new FileWriter("resources_export.csv", false))) {
                bw.write("id,tipo,estado,nombre\n");
                Map<Integer, Resource> resources = system.getResourcesSnapshot();
                for (Resource r : resources.values()) {
                    String tipo = org.iudigital.emergencies.Localization.resourceTypeToSpanish(r.getType());
                    String estado = org.iudigital.emergencies.Localization.resourceStatusToSpanish(r.getStatus());
                    String line = String.format("%d,%s,%s,\"%s\"\n", r.getId(), tipo, estado, r.getName().replaceAll("\"", "'"));
                    bw.write(line);
                }
                bw.flush();
                JOptionPane.showMessageDialog(this, "Recursos exportados a resources_export.csv", "Exportado", JOptionPane.INFORMATION_MESSAGE);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, "Error exportando resources: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    @Override
    public void onLog(String message) {
        
        String lvl = "INFO";
        String src = "Sistema";
        String msg = message;
        if (message == null) message = "";
        if (message.contains("[FALLO]") || message.toUpperCase().contains("FALLO") || message.toUpperCase().contains("ERROR")) lvl = "ERROR";
        else if (message.toUpperCase().contains("EXCEPCION")) lvl = "ERROR";
        else if (message.toUpperCase().contains("WARN")) lvl = "WARNING";
        if (message.toLowerCase().contains("operador")) src = "Operador";
        else if (message.toLowerCase().contains("recurso")) src = "Recurso";
        addLog(lvl, src, msg);
    }

    @Override
    public void onStateChange() {
        refreshViews();
    }

    @Override
    public void onStatsUpdate(long totalEmergencies, long completed, double avgResponseMs) {
        refreshViews();
    }

    
    private static class LogEntry {
        final String time;
        final String level;
        final String source;
        final String message;
        LogEntry(String time, String level, String source, String message) {
            this.time = time; this.level = level; this.source = source; this.message = message;
        }
    }

    
    private static class EventEntry {
        final String time;
        final String type;
        final String source;
        final String payload;
        EventEntry(String time, String type, String source, String payload) {
            this.time = time; this.type = type; this.source = source; this.payload = payload;
        }
    }

    

    
    private static class EmergencyRowRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            try {
                Object statusObj = table.getModel().getValueAt(table.convertRowIndexToModel(row), 4); 
                EmergencyStatus s = null;
                if (statusObj instanceof EmergencyStatus) s = (EmergencyStatus) statusObj;
                else if (statusObj != null) {
                    try { s = EmergencyStatus.valueOf(statusObj.toString()); } catch (Exception ignore) { s = null; }
                }

                if (!isSelected) {
                    if (s != null) {
                        switch (s) {
                            case RECEIVED: c.setBackground(new Color(0xEEEEEE)); break;
                            case TRIAGED: c.setBackground(new Color(0xFFF59D)); break; 
                            case RESOURCES_ASSIGNED: c.setBackground(new Color(0xFFCC80)); break; 
                            case IN_PROGRESS: c.setBackground(new Color(0xC8E6C9)); break; 
                            case TRANSPORTING: c.setBackground(new Color(0xB2EBF2)); break; 
                            case COMPLETED: c.setBackground(new Color(0xBBDEFB)); break; 
                            case CANCELED: c.setBackground(new Color(0xFFCDD2)); break; 
                            default: c.setBackground(Color.WHITE); break;
                        }
                    } else {
                        c.setBackground(Color.WHITE);
                    }
                } else {
                    c.setBackground(table.getSelectionBackground());
                }

                
                if (column == 4) {
                    if (s != null) setText(org.iudigital.emergencies.Localization.statusToSpanish(s));
                    else setText(value != null ? value.toString() : "");
                }
            } catch (Exception ex) {
                
            }
            return c;
        }
    }

}

