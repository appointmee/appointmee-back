package com.gg.turnlook.features.usuario;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.gg.turnlook.features.imagen.Imagen;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.usuario.rol.Rol;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;



/**
 * Cuenta de usuario. El alta deja la cuenta activa pero con el email sin
 * verificar: el login exige la verificación previa. La baja es lógica
 * ({@code activo = false}) y conserva la fila para el historial de turnos y
 * reseñas; {@code credencialesVersion} se incrementa al cambiar credenciales
 * para invalidar tokens y códigos emitidos con la versión anterior.
 */
@Entity
@Table(name = "usuarios")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Usuario {


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private String nombre;

    @Column(nullable = false)
    private String apellido;

    /** Correo único, normalizado a minúsculas antes de insertar. */
    @Column(unique = true, nullable = false)
    private String email;

    /** Hash de la contraseña; nunca se expone en JSON ni en toString. */
    @Column(nullable = true)
    @JsonIgnore
    @lombok.ToString.Exclude
    private String password;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDate fechaCreacion;

    /** false indica una cuenta dada de baja por el usuario o por un administrador. */
    @Column(nullable = false)
    private boolean activo = true;

    /** Solo las cuentas verificadas pueden iniciar sesión. */
    @Column(name = "email_verificado", nullable = false)
    private boolean emailVerificado = false;

    /** Se incrementa al cambiar contraseña, correo o al revocar sesiones. */
    @Column(name = "credenciales_version", nullable = false)
    private int credencialesVersion = 0;



    /** Foto de perfil en Cloudinary; null hasta que el usuario sube una. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "imagen_id")
    private Imagen fotoPerfil;


    /** Roles asignados; la relación se guarda en la tabla usuario_roles. */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "usuario_roles",
            joinColumns = @JoinColumn(name = "usuario_id"),
            inverseJoinColumns = @JoinColumn(name = "rol_id")
    )
    @JsonIgnoreProperties("usuarios")
    private Set<Rol> roles = new HashSet<>();


    /** Sucursales donde trabaja; lado inverso de Sucursal.empleados. */
    @ManyToMany(mappedBy = "empleados", fetch = FetchType.LAZY)
    @JsonIgnore
    private Set<Sucursal> sucursalesEmpleado = new HashSet<>();



    /** Fija la fecha de alta y normaliza el correo antes de persistir. */
    @PrePersist
    public void prePersist() {
        this.fechaCreacion = LocalDate.now();
        if (email != null) {
            email = email.toLowerCase();
        }
    }



    /**
     * Constructor usado en el alta: crea la cuenta activa, con credenciales sin
     * verificar y sin foto ni roles asignados.
     */
    public Usuario(String nombre, String apellido, String email, String password) {
        this.nombre = nombre;
        this.apellido = apellido;
        this.email = email;
        this.password = password;
    }

    /**
     * Compara por id: dos instancias con el mismo id representan el mismo
     * usuario. Las entidades nuevas (id null) no son iguales entre sí.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Usuario usuario)) return false;
        return id != null && id.equals(usuario.id);
    }

    /** Hash constante para no cambiar el valor cuando se asigna el id. */
    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

}



