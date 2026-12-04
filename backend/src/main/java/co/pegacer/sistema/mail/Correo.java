package co.pegacer.sistema.mail;

/** Envío de correos del sistema (invitaciones y restablecer contraseña). */
public interface Correo {
    /** true si hay proveedor de correo y dirección pública configurados (ver docs/CORREO.md). */
    boolean configurado();

    /** Envía el correo. Devuelve false si no está configurado o el proveedor lo rechazó (queda en el registro). */
    boolean enviar(String para, String nombre, String asunto, String texto);
}
