package com.gg.turnlook.features.servicio;

import com.gg.turnlook.features.imagen.Imagen;
import com.gg.turnlook.features.sucursal.Sucursal;
import com.gg.turnlook.features.usuario.Usuario;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;



@Entity
@Table(name = "servicios")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Servicio {

    /// ATRIBUTOS

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private String nombre;

    @Column(nullable = false)
    private String descripcion;

    @Column(nullable = false)
    private Integer duracion;

    @Column(nullable = false)
    private BigDecimal precio;

    @Column(nullable = false)
    private boolean activo = true;


    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "imagen_id")
    private Imagen fotoPerfil;


    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sucursal_id")
    private Sucursal sucursal;

    /// Empleados habilitados para atender este servicio en la sucursal del servicio.
    /// La asignación es independiente por sucursal porque el servicio pertenece a una sucursal.
    /// No se cargan por defecto para no impactar consultas existentes.
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "servicio_empleados",
            joinColumns = @JoinColumn(name = "servicio_id"),
            inverseJoinColumns = @JoinColumn(name = "empleado_id"),
            uniqueConstraints = @UniqueConstraint(
                    name = "uk_servicio_empleado",
                    columnNames = {"servicio_id", "empleado_id"})
    )
    private Set<Usuario> empleadosHabilitados = new HashSet<>();




    /// CONSTRUCTORES
    public Servicio(String nombre, String descripcion, Integer duracion, BigDecimal precio, Sucursal sucursal) {
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.duracion = duracion;
        this.precio = precio;
        this.sucursal = sucursal;
    }

}
