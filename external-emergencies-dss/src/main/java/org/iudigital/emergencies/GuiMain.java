package org.iudigital.emergencies;

import org.iudigital.emergencies.ui.GUIScreen;

import javax.swing.SwingUtilities;

public class GuiMain {
    public static void main(String[] args) {
        System.out.println("Iniciando GUI del Sistema de Gestión de Emergencias...");
        EmergencyManagementSystem system = new EmergencyManagementSystem();
        system.startService();
        
        system.enableAutoSimulation();

        SwingUtilities.invokeLater(() -> {
            GUIScreen gui = new GUIScreen(system, false);
            gui.setVisible(true);
        });
    }
}

