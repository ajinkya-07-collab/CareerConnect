package com.recruitment;

import java.sql.SQLException;
import java.util.Scanner;

public class AdminSetup {

    public static void main(String[] args) {

        Scanner scanner = new Scanner(System.in);

        System.out.println("=== CareerConnect Admin Setup ===");

        System.out.print("Enter admin full name: ");
        String fullName = scanner.nextLine();

        System.out.print("Enter admin email: ");
        String email = scanner.nextLine();

        System.out.print("Enter admin phone: ");
        String phone = scanner.nextLine();

        System.out.print("Enter admin password: ");
        String password = scanner.nextLine();

        UserDAO userDAO = new UserDAO();

        try {
            boolean created = userDAO.createAdmin(
                    fullName, email, password, phone
            );

            if (created) {
                System.out.println("Admin account created successfully!");
            } else {
                System.out.println("Admin account was not created.");
            }

        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                System.out.println("An account with this email already exists.");
            } else {
                System.out.println("Database error: " + e.getMessage());
            }
        }

        scanner.close();
    }
}