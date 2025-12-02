package org.iudigital.emergencies;

public class Main {
    public static void main(String[] args) {

        System.out.println("Iniciando Sistema de Gestión de Emergencias Médicas...");
        EmergencyManagementSystem system = new EmergencyManagementSystem();
        system.start();
    }
}
