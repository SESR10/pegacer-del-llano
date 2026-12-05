package co.pegacer.sistema.dto;

import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.List;

/** Peticiones y respuestas de invitaciones y de restablecer contraseña. */
public final class AccesoDtos {
    private AccesoDtos() { }

    /** La administradora invita a un trabajador. El correo es opcional: sin correo, el enlace se manda por WhatsApp. */
    public record InvitacionRequest(
            @NotBlank(message = "El nombre completo es obligatorio.") @Size(max = 120) String fullName,
            @Email(message = "El correo no es válido.") @Size(max = 120) String email,
            @NotBlank(message = "El rol es obligatorio.") String role) { }

    public record InvitacionDto(Long id, String fullName, String email, String role, String roleName,
                                Instant createdAt, Instant expiresAt) { }

    public record InvitacionesDto(boolean correoActivo, List<InvitacionDto> pendientes) { }

    /** Enlace recién creado: se muestra una sola vez para copiarlo o mandarlo por WhatsApp. */
    public record EnlaceDto(String url, Instant expiresAt, boolean correoEnviado, String fullName) { }

    public record TokenRequest(@NotBlank(message = "El enlace no es válido.") @Size(max = 100) String token) { }

    /** Lo que ve el trabajador al abrir su invitación. */
    public record InvitacionPublicaDto(String fullName, String email, String roleName, Instant expiresAt) { }

    public record AceptarInvitacionRequest(
            @NotBlank(message = "El enlace no es válido.") @Size(max = 100) String token,
            @NotBlank(message = "Escriba el usuario con el que va a entrar.")
            @Pattern(regexp = "^[a-zA-Z0-9._-]{3,50}$", message = "El usuario debe tener entre 3 y 50 letras, números, punto, guion o guion bajo.")
            String username,
            @Email(message = "El correo no es válido.") @Size(max = 120) String email,
            @NotBlank(message = "Escriba su contraseña.")
            @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres.")
            String password) { }

    public record OlvideRequest(@NotBlank(message = "Escriba su usuario o su correo.") @Size(max = 120) String usuarioOCorreo) { }

    public record RestablecerPublicoDto(String fullName, String username) { }

    public record RestablecerRequest(
            @NotBlank(message = "El enlace no es válido.") @Size(max = 100) String token,
            @NotBlank(message = "Escriba la nueva contraseña.")
            @Size(min = 8, max = 72, message = "La nueva contraseña debe tener entre 8 y 72 caracteres.")
            String password) { }
}
