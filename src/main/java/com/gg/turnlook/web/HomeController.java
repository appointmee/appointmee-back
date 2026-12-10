package com.gg.turnlook.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.view.RedirectView;


/**
 * Controlador web que expone la ruta raíz de la aplicación.
 * La implementación anterior redirigía al frontend estático legado, eliminado del backend.
 */
@Controller
public class HomeController {

    /**
     * Redirige la ruta raíz a la documentación de la API disponible en el backend.
     *
     * @return redirección HTTP a Swagger UI
     */
    @GetMapping("/")
    public RedirectView home() {
        return new RedirectView("/swagger-ui/index.html");
    }
}
