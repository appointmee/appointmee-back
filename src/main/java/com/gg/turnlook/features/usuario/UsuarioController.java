package com.gg.turnlook.features.usuario;

import com.gg.turnlook.auth.dto.LoginDTO;
import com.gg.turnlook.features.usuario.dto.UsuarioEmailDTO;
import com.gg.turnlook.features.usuario.dto.UsuarioMeDTO;
import com.gg.turnlook.features.usuario.dto.UsuarioModificarDTO;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;








/** Gestión de la cuenta propia y consultas administrativas de usuarios. */
@RestController
@RequestMapping("/usuarios")
@CrossOrigin(origins = "*")
public class UsuarioController {



    private final UsuarioService usuarioService;



    public UsuarioController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }




    /**
     * Intenta recuperar una cuenta desactivada. La validación de credenciales
     * termina en un rechazo: la reactivación requiere intervención administrativa.
     *
     * @param login correo y contraseña de la cuenta
     * @return mensaje de éxito (no se alcanza en el flujo actual)
     */
    @PostMapping("/recuperar-cuenta")
    public ResponseEntity<?> recuperarCuenta(@Valid @RequestBody LoginDTO login){

        usuarioService.recuperarCuenta(login);
        return ResponseEntity.ok().body("Su cuenta fue activada correctamente. " +
                "Ya puede iniciar sesion");
    }


    /**
     * @param userEmail correo de la sesión autenticada
     * @return id, roles y foto del usuario actual
     */
    @GetMapping("/me")
    public ResponseEntity<UsuarioMeDTO> getMe(@AuthenticationPrincipal String userEmail){

        return ResponseEntity.ok().body(usuarioService.getMe(userEmail));
    }


    /**
     * Modificación parcial, permitida al propio usuario o a un administrador.
     *
     * @param userId usuario a modificar
     * @param usuario campos a actualizar
     * @param userEmail correo de la sesión autenticada
     * @return mensaje de confirmación
     */
    @PatchMapping("/modificar/{userId}")
    public ResponseEntity<?> modificarUsuario(@PathVariable("userId") Integer userId,
                                              @Valid @RequestBody UsuarioModificarDTO usuario,
                                              @AuthenticationPrincipal String userEmail) {

        usuarioService.modificarUsuario(usuario, userId, userEmail);
        return ResponseEntity.ok().body("Usuario modificado");
    }


    /**
     * Da de baja a otro usuario y cancela sus turnos pendientes.
     *
     * @param userId usuario a eliminar
     * @param userEmail correo del administrador autenticado
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @DeleteMapping("/eliminar/{userId}")
    public ResponseEntity<?> eliminarUsuario(@PathVariable("userId") Integer userId,
                                             @AuthenticationPrincipal String userEmail) {

        usuarioService.eliminarUsuario(userId, userEmail);
        return ResponseEntity.ok().body("Se eliminó al usuario");
    }

    /**
     * Reactiva una cuenta previamente dada de baja.
     *
     * @param userId usuario a reactivar
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @PatchMapping("/activar/{userId}")
    public ResponseEntity<?> activarUsuario(@PathVariable("userId") Integer userId) {
        usuarioService.activarUsuario(userId);
        return ResponseEntity.ok().body("Se activó al usuario");
    }


    /**
     * Baja voluntaria de la cuenta del cliente autenticado.
     *
     * @param userEmail correo de la sesión autenticada
     * @return mensaje de confirmación
     */
    @PreAuthorize("hasRole('CLIENTE')")
    @DeleteMapping("/borrar-cuenta")
    public ResponseEntity<?> borrarUsuario(@AuthenticationPrincipal String userEmail) {

        usuarioService.borrarCuentaPropia(userEmail);
        return ResponseEntity.ok().body("Se eliminó la cuenta");
    }


    /**
     * @return primera página del listado administrativo de usuarios
     */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @GetMapping("/listar")
    public ResponseEntity<?> listarUsuarios() {

        return ResponseEntity.ok().body(usuarioService.listarUsuarios());
    }


    /**
     * Listado administrativo filtrado, sin paginación explícita.
     *
     * @param nombre filtro parcial opcional
     * @param apellido filtro parcial opcional
     * @param activo filtro de estado opcional
     * @param email filtro parcial opcional
     * @param rol filtro por nombre de rol, opcional
     * @return primera página de los usuarios que coinciden
     */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @GetMapping("/listar/filtrar")
    public ResponseEntity<?> filtrarListaUsuarios(
            @RequestParam(required = false) String nombre,
            @RequestParam(required = false) String apellido,
            @RequestParam(required = false) Boolean activo,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String rol) {

        return ResponseEntity.ok().body(usuarioService.filtrarListaUsuarios(
                nombre, apellido, activo, email, rol));
    }

    /**
     * Listado administrativo paginado: aplica los mismos filtros que
     * /listar/filtrar y devuelve 10 usuarios por página con total de filas.
     *
     * @param page número de página (por defecto 0)
     * @return página de usuarios con metadatos de paginación
     */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @GetMapping("/listar/paginado")
    public ResponseEntity<?> listarUsuariosPaginados(
            @RequestParam(required = false) String nombre,
            @RequestParam(required = false) String apellido,
            @RequestParam(required = false) Boolean activo,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String rol,
            @RequestParam(name = "page", defaultValue = "0") String page) {

        return ResponseEntity.ok().body(usuarioService.listarUsuariosPaginados(
                nombre, apellido, activo, email, rol, page));
    }


    /**
     * @param userId usuario cuyo perfil se consulta
     * @param userEmail correo de la sesión autenticada
     * @return perfil del usuario, restringido al interesado o a un administrador
     */
    @GetMapping("/{userId}")
    public ResponseEntity<?> filtrarUsuariosId(@PathVariable("userId") Integer userId,
                                               @AuthenticationPrincipal String userEmail) {

        return ResponseEntity.ok().body(usuarioService.verPerfilPorId(userId, userEmail));
    }


    /**
     * Busca un usuario por correo para perfiles de empleador/administración.
     * El criterio viaja en el cuerpo por el contrato existente del endpoint.
     *
     * @param userEmail correo buscado
     * @param auth autenticación de la sesión, sin uso directo en el método
     * @return datos públicos del usuario encontrado
     */
    @PreAuthorize("hasAnyRole('EMPLEADOR','ADMINISTRADOR')")
    @GetMapping("/email")
    public ResponseEntity<?> filtrarUsuariosEmail(@Valid @RequestBody UsuarioEmailDTO userEmail,
                                                  Authentication auth) {

        return ResponseEntity.ok().body(usuarioService.listarUsuariosPorEmail(userEmail));
    }


    /**
     * Elimina la foto de perfil del usuario autenticado.
     *
     * @param email correo de la sesión autenticada
     * @return mensaje de confirmación
     */
    @DeleteMapping("/eliminar/foto-perfil")
    public ResponseEntity<?> eliminarFotoPerfil(@AuthenticationPrincipal String email){

        usuarioService.eliminarFotoPerfil(email);
        return ResponseEntity.ok().body("Se eliminó la foto de perfil");
    }
}
