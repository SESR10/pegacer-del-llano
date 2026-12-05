package co.pegacer.sistema.entity;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * Enlace de un solo uso: invitación a crear un usuario o enlace para restablecer la contraseña.
 * El enlace se entrega una sola vez; en la base solo queda su SHA-256 ({@code tokenHash}).
 */
@Entity
@Table(name = "access_links")
public class AccessLink {
    public enum Purpose { INVITACION, RESTABLECER }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Purpose purpose;
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;
    /** RESTABLECER: el usuario. INVITACION: el usuario que se creó al aceptarla. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private AppUser user;
    @Column(name = "full_name", length = 120)
    private String fullName;
    @Column(length = 120)
    private String email;
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "role_id")
    private Role role;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private AppUser createdBy;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
    @Column(name = "used_at")
    private Instant usedAt;
    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    protected AccessLink() { }

    public AccessLink(Purpose purpose, String tokenHash, Instant expiresAt, AppUser createdBy) {
        this.purpose = purpose;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.createdBy = createdBy;
    }

    @PrePersist
    void prePersist() { if (createdAt == null) createdAt = Instant.now(); }

    /** Se puede usar: no se usó, no se canceló y no ha vencido. */
    public boolean isUsable(Instant now) { return usedAt == null && cancelledAt == null && expiresAt.isAfter(now); }

    public Long getId() { return id; }
    public Purpose getPurpose() { return purpose; }
    public AppUser getUser() { return user; }
    public void setUser(AppUser user) { this.user = user; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public AppUser getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getUsedAt() { return usedAt; }
    public void markUsed(Instant at) { this.usedAt = at; }
    public Instant getCancelledAt() { return cancelledAt; }
    public void cancel(Instant at) { this.cancelledAt = at; }
}
