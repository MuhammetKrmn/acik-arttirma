package com.acikarttirma.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import java.time.Instant;

/**
 * Kullanıcı hesabı. Misafir (is_guest) veya e-postayla kayıtlı.
 * name: benzersiz, değişmez isim (liderlik tablosu). username: nickname, oyunda görünen ad, değişebilir.
 * Kimlik her iki türde de player_token ile belirlenir (X-Player-Token).
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Long id;

    @Column(name = "name", nullable = false, length = 20)
    private String name;

    @Column(name = "username", nullable = false)
    private String username;

    @Column(name = "avatar_id", nullable = false)
    private short avatarId = 1;

    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword = false;

    @Column(name = "is_guest", nullable = false)
    private boolean guest = true;

    @Column(name = "email")
    private String email;

    @Column(name = "password_hash")
    private String passwordHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "player_token", nullable = false, updatable = false, length = 36)
    private String playerToken = UUID.randomUUID().toString();

    protected User() {
    }

    public User(String name, String username) {
        this.name = name;
        this.username = username;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getAvatarId() { return avatarId; }
    public void setAvatarId(int avatarId) { this.avatarId = (short) avatarId; }
    public boolean isMustChangePassword() { return mustChangePassword; }
    public void setMustChangePassword(boolean mustChangePassword) { this.mustChangePassword = mustChangePassword; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public boolean isGuest() { return guest; }
    public void setGuest(boolean guest) { this.guest = guest; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public Instant getCreatedAt() { return createdAt; }
    public String getPlayerToken() { return playerToken; }
}