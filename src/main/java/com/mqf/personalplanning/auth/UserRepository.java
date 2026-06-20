package com.mqf.personalplanning.auth;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

@Repository
public class UserRepository {

    private final JdbcClient jdbcClient;

    public UserRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public Optional<AppUser> findByUsername(String username) {
        return jdbcClient.sql("""
                        select id, username, password_hash, role, enabled, created_at, updated_at
                        from users
                        where username = :username
                        """)
                .param("username", username)
                .query(this::mapUser)
                .optional();
    }

    public Optional<AppUser> findById(UUID id) {
        return jdbcClient.sql("""
                        select id, username, password_hash, role, enabled, created_at, updated_at
                        from users
                        where id = :id
                        """)
                .param("id", id)
                .query(this::mapUser)
                .optional();
    }

    public void insert(AppUser user) {
        jdbcClient.sql("""
                        insert into users (id, username, password_hash, role, enabled, created_at, updated_at)
                        values (:id, :username, :passwordHash, :role, :enabled, :createdAt, :updatedAt)
                        """)
                .param("id", user.id())
                .param("username", user.username())
                .param("passwordHash", user.passwordHash())
                .param("role", user.role().name())
                .param("enabled", user.enabled())
                .param("createdAt", user.createdAt())
                .param("updatedAt", user.updatedAt())
                .update();
    }

    private AppUser mapUser(ResultSet resultSet, int rowNumber) throws SQLException {
        return new AppUser(
                resultSet.getObject("id", UUID.class),
                resultSet.getString("username"),
                resultSet.getString("password_hash"),
                UserRole.valueOf(resultSet.getString("role")),
                resultSet.getBoolean("enabled"),
                resultSet.getObject("created_at", java.time.OffsetDateTime.class),
                resultSet.getObject("updated_at", java.time.OffsetDateTime.class)
        );
    }
}
