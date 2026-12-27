package com.charles.pronostics.service;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Les profils du foyer : un nom, sans mot de passe. */
@Service
public class PlayerService {

    public record Player(long id, String name) {}

    private final JdbcTemplate jdbc;

    public PlayerService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Player> list() {
        return jdbc.query(
                "SELECT id, name FROM player ORDER BY name", (rs, i) -> new Player(rs.getLong(1), rs.getString(2)));
    }

    public Player create(String name) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty() || clean.length() > 30) {
            throw new IllegalArgumentException("Le nom doit faire de 1 à 30 caractères.");
        }
        try {
            Long id = jdbc.queryForObject("INSERT INTO player (name) VALUES (?) RETURNING id", Long.class, clean);
            return new Player(id, clean);
        } catch (DuplicateKeyException e) {
            throw new ConflictException("Ce profil existe déjà.");
        }
    }

    public void require(long id) {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM player WHERE id = ?", Integer.class, id);
        if (n == null || n == 0) {
            throw new EntityNotFoundException("Profil introuvable : " + id);
        }
    }
}
