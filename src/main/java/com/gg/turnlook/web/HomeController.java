package com.gg.turnlook.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.view.RedirectView;


/**
 * Controlador web que expone la ruta raíz de la aplicación.
 * Redirige a la pantalla de inicio de sesión del frontend estático.
 */
@Controller
public class HomeController {

    /**
     * Redirige las solicitudes a la raíz hacia la página de login.
     *
     * @return redirección HTTP a la vista de inicio de sesión
     */
    @GetMapping("/")
    public RedirectView home() {
        return new RedirectView("/login-folder/Login.html");
    }
}