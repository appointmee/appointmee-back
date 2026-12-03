package com.gg.turnlook.auth;

import com.gg.turnlook.common.exception.NotFoundException;
import com.gg.turnlook.features.usuario.Usuario;
import com.gg.turnlook.features.usuario.UsuarioService;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;






/**
 * Adaptador de usuarios del dominio al modelo {@link UserDetails} de Spring Security.
 * Carga el usuario por email y expone sus roles en el formato esperado por el framework.
 */
@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UsuarioService usuarioService;

    public CustomUserDetailsService(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    /**
     * Carga un usuario para el proceso de autenticación de Spring Security.
     *
     * @param email email usado como nombre de usuario
     * @return detalles de seguridad con credenciales y roles
     * @throws UsernameNotFoundException si no existe un usuario con el email indicado
     */
    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {

        Usuario usuario;

       try {
           usuario = usuarioService.listarUsuarioPorEmail(email);
       }catch (NotFoundException e){
           throw new UsernameNotFoundException("Usuario no encontrado");
       }

        return User.builder()
                .username(usuario.getEmail())
                .password(usuario.getPassword())
                .roles(usuarioService.setRolesComoString(usuario).toArray(String[]::new))
                .build();
    }
}

