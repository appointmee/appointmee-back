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



/**
 * Servicio ofrecido por una sucursal. La baja es lógica ({@link #activo}) para
 * conservar el historial de turnos. La relación con empleados habilitados es
 * independiente por sucursal, ya que el servicio pertenece a una sola sucursal.
 */
@Entity
@Table(name = "servicios")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Servicio {


    /** Identificador generado por la base de datos. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Nombre público del servicio. */
    @Column(nullable = false)
    private String nombre;

    /** Descripción mostrada en los listados y el detalle. */
    @Column(nullable = false)
    private String descripcion;

    /** Duración en minutos, múltiplo de 30; validada en el servicio. */
    @Column(nullable = false)
    private Integer duracion;

    /** Precio del servicio, con hasta dos decimales. */
    @Column(nullable = false)
    private BigDecimal precio;

    /** Vigencia del servicio: false lo oculta de los listados sin borrarlo. */
    @Column(nullable = false)
    private boolean activo = true;


    /** Imagen del servicio; puede no tener foto. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "imagen_id")
    private Imagen fotoPerfil;


    /** Sucursal que presta el servicio y define su disponibilidad horaria. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sucursal_id")
    private Sucursal sucursal;

    /**
     * Empleados habilitados para atender el servicio en su sucursal. Se carga
     * de forma diferida para no afectar las consultas de listado; la tabla de
     * unión evita duplicar una misma asignación.
     */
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




    /**
     * Crea un servicio activo de una sucursal. La imagen se asigna aparte
     * después de crearla en el proveedor de imágenes.
     *
     * @param nombre nombre público del servicio
     * @param descripcion descripción del servicio
     * @param duracion duración en minutos, múltiplo de 30
     * @param precio precio del servicio
     * @param sucursal sucursal que lo ofrece
     */
    public Servicio(String nombre, String descripcion, Integer duracion, BigDecimal precio, Sucursal sucursal) {
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.duracion = duracion;
        this.precio = precio;
        this.sucursal = sucursal;
    }

}
