package com.recruitment;

import java.sql.SQLException;
import java.util.Scanner;

public class RecruiterSetup {

    public static void main(String[] args) {

        Scanner scanner = new Scanner(System.in);

        System.out.println("=== CareerConnect Recruiter Setup ===");

        System.out.print("Enter recruiter full name: ");
        String fullName = scanner.nextLine();

        System.out.print("Enter recruiter email: ");
        String email = scanner.nextLine();

        System.out.print("Enter recruiter phone: ");
        String phone = scanner.nextLine();

        System.out.print("Enter recruiter password: ");
        String password = scanner.nextLine();

        UserDAO userDAO = new UserDAO();

        try {
            boolean created = userDAO.createRecruiter(
                    fullName, email, password, phone
            );

            if (created) {
                System.out.println(
                        "Recruiter account created successfully!"
                );
            } else {
                System.out.println(
                        "Recruiter account was not created."
                );
            }

        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                System.out.println(
                        "An account with this email already exists."
                );
            } else {
                System.out.println(
                        "Database error: " + e.getMessage()
                );
            }
        }

        scanner.close();
    }
}