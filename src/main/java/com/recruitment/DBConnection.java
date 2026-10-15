package com.recruitment;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DBConnection {

        private static final String URL = "jdbc:mysql://localhost:3306/careerconnect";

        static final String USER = "root";

        static final String PASSWORD = "Ajinkya@88";

        public static Connection getConnection() throws SQLException {

                return DriverManager.getConnection(URL, USER, PASSWORD);
        }
}
