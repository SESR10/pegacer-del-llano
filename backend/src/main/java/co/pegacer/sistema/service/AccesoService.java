package co.pegacer.sistema.service;

import co.pegacer.sistema.dto.AccesoDtos.*;
import co.pegacer.sistema.dto.UserDto;
import co.pegacer.sistema.entity.AccessLink;
import co.pegacer.sistema.entity.AccessLink.Purpose;
import co.pegacer.sistema.entity.AppUser;
import co.pegacer.sistema.entity.Role;
import co.pegacer.sistema.exception.BusinessException;
import co.pegacer.sistema.mail.Correo;
import co.pegacer.sistema.repository.AccessLinkRepository;
import co.pegacer.sistema.repository.RoleRepository;
import co.pegacer.sistema.repository.UserRepository;
import co.pegacer.sistema.security.CurrentUser;
import co.pegacer.sistema.security.LoginAttempts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Invitaciones (la administradora invita, el trabajador crea su usuario y contraseña) y restablecer contraseña
 * (por correo, o con un enlace que la administradora manda por WhatsApp). Todos los enlaces son de un solo uso,
 * vencen y en la base solo queda su SHA-256.
 */
@Service
public class AccesoService {
    private static final Logger log = LoggerFactory.getLogger(AccesoService.class);
    static final Duration VIGENCIA_INVITACION = Duration.ofDays(7);
    static final Duration VIGENCIA_RESTABLECER_CORREO = Duration.ofHours(1);
    static final Duration VIGENCIA_RESTABLECER_ADMIN = Duration.ofHours(24);
    /** "¿Olvidó su contraseña?": máximo de pedidos por IP y por usuario/correo cada 15 minutos. */
    static final int MAX_OLVIDE_POR_IP = 10;
    static final int MAX_OLVIDE_POR_DATO = 3;
    static final Duration VENTANA_OLVIDE = Duration.ofMinutes(15);
    public static final String MENSAJE_OLVIDE = "Si el usuario o correo existe y tiene correo registrado, le enviamos un enlace "
            + "para crear una contraseña nueva (revise también la carpeta de spam). Si no le llega, pídale a la administradora "
            + "un enlace por WhatsApp.";
    private static final String ENLACE_INVALIDO = "Este enlace ya se usó, venció o no es válido. Pídale uno nuevo a la administradora.";

    private final AccessLinkRepository links;
    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final CurrentUser currentUser;
    private final LoginAttempts loginAttempts;
    private final Correo correo;
    private final String urlPublica;
    private final String empresa;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Deque<Instant>> pedidosOlvide = new ConcurrentHashMap<>();

    public AccesoService(AccessLinkRepository links, UserRepository users, RoleRepository roles, PasswordEncoder encoder,
                         AuditService audit, CurrentUser currentUser, LoginAttempts loginAttempts, Correo correo,
                         @Value("${app.url-publica:}") String urlPublica,
                         @Value("${app.correo.remitente-nombre:PEGACER DEL LLANO}") String empresa) {
        this.links = links;
        this.users = users;
        this.roles = roles;
        this.encoder = encoder;
        this.audit = audit;
        this.currentUser = currentUser;
        this.loginAttempts = loginAttempts;
        this.correo = correo;
        this.urlPublica = urlPublica.trim().replaceAll("/+$", "");
        this.empresa = empresa;
        this.clock = Clock.systemUTC();
    }

    // ---------- Invitaciones (administradora) ----------

    @Transactional(readOnly = true)
    public InvitacionesDto pendientes() {
        List<InvitacionDto> list = links
                .findByPurposeAndUsedAtIsNullAndCancelledAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(Purpose.INVITACION, now())
                .stream().map(AccesoService::dto).toList();
        return new InvitacionesDto(correo.configurado(), list);
    }

    @Transactional
    public EnlaceDto invitar(InvitacionRequest req) {
        Role role = roles.findByCode(req.role().trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new BusinessException("El rol " + req.role() + " no existe."));
        String token = nuevoToken();
        AccessLink l = new AccessLink(Purpose.INVITACION, hash(token), now().plus(VIGENCIA_INVITACION), currentUser.entityOrNull());
        l.setFullName(req.fullName().trim());
        l.setEmail(blankToNull(req.email()));
        l.setRole(role);
        l = links.save(l);
        String url = base() + "/#/invitacion/" + token;
        boolean enviado = l.getEmail() != null && correo.enviar(l.getEmail(), l.getFullName(),
                "Invitación al sistema de " + empresa,
                "Hola " + l.getFullName() + ":\n\n"
                + "La administradora de " + empresa + " lo invitó al Sistema Integral de Producción con el rol "
                + role.getName() + ".\n\nAbra este enlace para crear su usuario y contraseña (vence en 7 días y sirve una sola vez):\n"
                + url + "\n\nSi usted no esperaba esta invitación, ignore este correo.");
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("nombre", l.getFullName());
        d.put("rol", role.getCode());
        d.put("correoEnviado", enviado);
        audit.log("CREAR_INVITACION", "access_link", l.getId(), d);
        return new EnlaceDto(url, l.getExpiresAt(), enviado, l.getFullName());
    }

    @Transactional
    public void cancelarInvitacion(Long id) {
        AccessLink l = links.findById(id).filter(x -> x.getPurpose() == Purpose.INVITACION)
                .orElseThrow(() -> new BusinessException("La invitación no existe.", HttpStatus.NOT_FOUND));
        if (l.getUsedAt() != null) throw new BusinessException("Esa invitación ya se usó.");
        if (l.getCancelledAt() == null) l.cancel(now());
        audit.log("CANCELAR_INVITACION", "access_link", l.getId(), Map.of("nombre", l.getFullName()));
    }

    // ---------- Invitaciones (trabajador, sin sesión) ----------

    @Transactional(readOnly = true)
    public InvitacionPublicaDto verInvitacion(String token) {
        AccessLink l = vigente(token, Purpose.INVITACION, false);
        return new InvitacionPublicaDto(l.getFullName(), l.getEmail(), l.getRole().getName(), l.getExpiresAt());
    }

    @Transactional
    public UserDto aceptarInvitacion(AceptarInvitacionRequest req) {
        AccessLink l = vigente(req.token(), Purpose.INVITACION, true);
        String username = req.username().trim().toLowerCase(Locale.ROOT);
        if (users.existsByUsernameIgnoreCase(username)) {
            throw new BusinessException("El usuario " + username + " ya existe. Escoja otro.", HttpStatus.CONFLICT);
        }
        AppUser u = new AppUser();
        u.setUsername(username);
        u.setFullName(l.getFullName());
        String email = blankToNull(req.email());
        u.setEmail(email != null ? email : l.getEmail());
        u.setRole(l.getRole());
        u.setPasswordHash(encoder.encode(req.password()));
        u = users.save(u);
        l.markUsed(now());
        l.setUser(u);
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("usuario", u.getUsername());
        d.put("rol", u.getRole().getCode());
        d.put("invitadoPor", l.getCreatedBy() == null ? null : l.getCreatedBy().getUsername());
        audit.log(u, "ACEPTAR_INVITACION", "user", u.getId(), d);
        return UserDto.of(u);
    }

    // ---------- Restablecer contraseña ----------

    /** "¿Olvidó su contraseña?": responde siempre lo mismo, para no revelar qué usuarios o correos existen. */
    @Transactional
    public void olvide(String usuarioOCorreo, String ip) {
        String dato = usuarioOCorreo.trim().toLowerCase(Locale.ROOT);
        if (!permitido("ip:" + ip, MAX_OLVIDE_POR_IP)) {
            throw new BusinessException("Demasiados pedidos. Espere unos minutos e intente de nuevo.", HttpStatus.TOO_MANY_REQUESTS);
        }
        if (!permitido("dato:" + dato, MAX_OLVIDE_POR_DATO)) return;
        List<AppUser> found = dato.contains("@") ? users.findByEmailIgnoreCase(dato)
                : users.findByUsernameIgnoreCase(dato).map(List::of).orElse(List.of());
        for (AppUser u : found) {
            if (!u.isActive() || u.getEmail() == null) continue;
            if (!correo.configurado()) {
                log.info("Pedido de restablecer contraseña sin correo configurado (usuario id {}).", u.getId());
                continue;
            }
            String url = crearRestablecer(u, VIGENCIA_RESTABLECER_CORREO, u);
            boolean enviado = correo.enviar(u.getEmail(), u.getFullName(), "Crear una contraseña nueva · " + empresa,
                    "Hola " + u.getFullName() + ":\n\n"
                    + "Alguien pidió crear una contraseña nueva para su usuario \"" + u.getUsername() + "\" en el sistema de "
                    + empresa + ".\n\nAbra este enlace (vence en 1 hora y sirve una sola vez):\n" + url
                    + "\n\nSi usted no lo pidió, ignore este correo: su contraseña actual sigue funcionando.");
            audit.log(u, "PEDIR_RESTABLECER_CONTRASENA", "user", u.getId(),
                    Map.of("usuario", u.getUsername(), "correoEnviado", enviado, "ip", ip == null ? "" : ip));
        }
    }

    /** La administradora genera un enlace para mandarlo por WhatsApp (o por correo si el usuario tiene). */
    @Transactional
    public EnlaceDto enlaceRestablecer(Long userId) {
        AppUser u = users.findById(userId).orElseThrow(() -> new BusinessException("El usuario no existe.", HttpStatus.NOT_FOUND));
        if (!u.isActive()) throw new BusinessException("El usuario está inactivo. Actívelo primero.");
        String url = crearRestablecer(u, VIGENCIA_RESTABLECER_ADMIN, currentUser.entityOrNull());
        boolean enviado = u.getEmail() != null && correo.enviar(u.getEmail(), u.getFullName(),
                "Crear una contraseña nueva · " + empresa,
                "Hola " + u.getFullName() + ":\n\nLa administradora de " + empresa + " le envía este enlace para crear una "
                + "contraseña nueva para su usuario \"" + u.getUsername() + "\" (vence en 24 horas y sirve una sola vez):\n" + url);
        audit.log("CREAR_ENLACE_RESTABLECER", "user", u.getId(), Map.of("usuario", u.getUsername(), "correoEnviado", enviado));
        return new EnlaceDto(url, now().plus(VIGENCIA_RESTABLECER_ADMIN), enviado, u.getFullName());
    }

    @Transactional(readOnly = true)
    public RestablecerPublicoDto verRestablecer(String token) {
        AppUser u = vigente(token, Purpose.RESTABLECER, false).getUser();
        return new RestablecerPublicoDto(u.getFullName(), u.getUsername());
    }

    @Transactional
    public void restablecer(RestablecerRequest req) {
        AccessLink l = vigente(req.token(), Purpose.RESTABLECER, true);
        AppUser u = l.getUser();
        if (!u.isActive()) throw new BusinessException("Su usuario está inactivo. Hable con la administradora.");
        u.setPasswordHash(encoder.encode(req.password()));
        Instant now = now();
        l.markUsed(now);
        cancelarRestablecer(u, now);
        loginAttempts.succeeded(u.getUsername());
        audit.log(u, "RESTABLECER_CONTRASENA", "user", u.getId(), Map.of("usuario", u.getUsername()));
    }

    // ---------- Apoyo ----------

    private String crearRestablecer(AppUser u, Duration vigencia, AppUser creador) {
        // Solo sirve el enlace más reciente.
        cancelarRestablecer(u, now());
        String token = nuevoToken();
        AccessLink l = new AccessLink(Purpose.RESTABLECER, hash(token), now().plus(vigencia), creador);
        l.setUser(u);
        links.save(l);
        return base() + "/#/restablecer/" + token;
    }

    private void cancelarRestablecer(AppUser u, Instant at) {
        links.findByPurposeAndUserAndUsedAtIsNullAndCancelledAtIsNull(Purpose.RESTABLECER, u).forEach(x -> x.cancel(at));
    }

    private AccessLink vigente(String token, Purpose purpose, boolean forUpdate) {
        String h = hash(token == null ? "" : token.trim());
        Optional<AccessLink> l = forUpdate ? links.findForUpdateByTokenHash(h) : links.findByTokenHash(h);
        return l.filter(x -> x.getPurpose() == purpose && x.isUsable(now()))
                .orElseThrow(() -> new BusinessException(ENLACE_INVALIDO, HttpStatus.GONE));
    }

    /** Dirección del sistema para los enlaces: APP_URL, o la de la petición de la administradora si falta. */
    private String base() {
        if (!urlPublica.isEmpty()) return urlPublica;
        return ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString().replaceAll("/+$", "");
    }

    private synchronized boolean permitido(String key, int max) {
        Instant now = now();
        Deque<Instant> q = pedidosOlvide.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!q.isEmpty() && !q.peekFirst().isAfter(now.minus(VENTANA_OLVIDE))) q.pollFirst();
        if (q.size() >= max) return false;
        q.addLast(now);
        if (pedidosOlvide.size() > 10_000) pedidosOlvide.values().removeIf(Deque::isEmpty);
        return true;
    }

    /** Solo para pruebas. */
    public void reiniciarLimites() { pedidosOlvide.clear(); }

    private String nuevoToken() {
        byte[] b = new byte[32];
        random.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private Instant now() { return clock.instant(); }

    private static InvitacionDto dto(AccessLink l) {
        return new InvitacionDto(l.getId(), l.getFullName(), l.getEmail(), l.getRole().getCode(), l.getRole().getName(),
                l.getCreatedAt(), l.getExpiresAt());
    }

    private static String blankToNull(String v) { return v == null || v.isBlank() ? null : v.trim(); }
}
