package co.pegacer.sistema.controller;

import co.pegacer.sistema.dto.AccesoDtos.*;
import co.pegacer.sistema.dto.ApiResponse;
import co.pegacer.sistema.dto.UserDto;
import co.pegacer.sistema.service.AccesoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Lo único que se puede usar sin sesión, además de iniciar sesión: aceptar una invitación y restablecer la contraseña.
 * El enlace va en el cuerpo (POST) y no en la dirección, para que no quede en registros de acceso.
 */
@Tag(name = "Acceso sin sesión (invitaciones y contraseña olvidada)")
@RestController
@RequestMapping("/api/public")
public class AccesoPublicoController {
    private final AccesoService acceso;

    public AccesoPublicoController(AccesoService acceso) { this.acceso = acceso; }

    @Operation(summary = "Ver a quién es y con qué rol una invitación")
    @PostMapping("/invitations/info")
    public ApiResponse<InvitacionPublicaDto> invitacion(@Valid @RequestBody TokenRequest req) {
        return ApiResponse.ok(acceso.verInvitacion(req.token()));
    }

    @Operation(summary = "Crear mi usuario y contraseña desde la invitación")
    @PostMapping("/invitations/accept")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<UserDto> aceptar(@Valid @RequestBody AceptarInvitacionRequest req) {
        return ApiResponse.ok("Usuario creado. Ya puede entrar.", acceso.aceptarInvitacion(req));
    }

    @Operation(summary = "Olvidé mi contraseña: envía un enlace al correo registrado")
    @PostMapping("/password/forgot")
    public ApiResponse<Void> olvide(@Valid @RequestBody OlvideRequest req, HttpServletRequest http) {
        acceso.olvide(req.usuarioOCorreo(), http.getRemoteAddr());
        return ApiResponse.ok(AccesoService.MENSAJE_OLVIDE, null);
    }

    @Operation(summary = "Ver de quién es un enlace para restablecer la contraseña")
    @PostMapping("/password/reset/info")
    public ApiResponse<RestablecerPublicoDto> restablecerInfo(@Valid @RequestBody TokenRequest req) {
        return ApiResponse.ok(acceso.verRestablecer(req.token()));
    }

    @Operation(summary = "Crear una contraseña nueva con el enlace")
    @PostMapping("/password/reset")
    public ApiResponse<Void> restablecer(@Valid @RequestBody RestablecerRequest req) {
        acceso.restablecer(req);
        return ApiResponse.ok("Contraseña actualizada. Ya puede entrar.", null);
    }
}
