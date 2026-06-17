package com.epsi.tp;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.logging.Level;
import java.util.logging.Logger;

public class UserService {

    private static final Logger LOGGER = Logger.getLogger(UserService.class.getName());

    // Mot de passe chargé depuis une variable d'environnement (aucun secret en dur)
    private final String dbPassword = System.getenv("DB_PASSWORD");

    public void login(String username, String password) {
        LOGGER.info("Tentative de connexion de l'utilisateur : " + username);

        if ("admin".equals(username) && "admin".equals(password)) {
            LOGGER.info("Administrateur connecté avec succès.");
        } else {
            LOGGER.warning("Identifiants invalides.");
        }
    }

    public void getUserDetails(String username) {
        String query = "SELECT * FROM users WHERE username = ?";

        try (Connection conn = DriverManager.getConnection(
                "jdbc:mysql://localhost:3306/mydb", "root", dbPassword);
             PreparedStatement stmt = conn.prepareStatement(query)) {

            stmt.setString(1, username);

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    LOGGER.info("Utilisateur trouvé : " + rs.getString("username"));
                }
            }
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Erreur lors de la récupération des détails utilisateur", e);
        }
    }

    public String complexMethod(int a, int b, int c) {
        if (a <= 0) {
            return "A est négatif";
        }
        if (b <= 0) {
            return c > 0 ? "B est négatif" : "B et C sont négatifs";
        }
        return c > 0 ? "Tous positifs" : "C est négatif";
    }
}
