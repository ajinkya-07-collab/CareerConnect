package com.recruitment;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DBConnection {

        public static Connection getConnection() throws SQLException {
                return DriverManager.getConnection(
                        System.getenv().getOrDefault(
                                "DB_URL", "jdbc:mysql://localhost:3306/careerconnect"),
                        System.getenv().getOrDefault("DB_USER", "root"),
                        System.getenv("DB_PASSWORD")
                );
        }
}