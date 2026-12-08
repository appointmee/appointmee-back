package com.gg.turnlook.features.sucursal;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.gg.turnlook.common.util.DiasSemanaConverter;
import com.gg.turnlook.features.imagen.Imagen;
import com.gg.turnlook.features.sucursal.categoria.Categoria;
import com.gg.turnlook.features.usuario.Usuario;
import jakarta.persistence.*;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;






/**
 * Datos maestros de una sucursal: horario de atención, días de apertura, ubicación
 * geográfica y vínculos con categoría, empleador y empleados. Las sucursales
 * creadas con el alta actual exigen ubicación completa; las filas heredadas
 * pueden conservar esos campos en null y siguen siendo válidas para el historial.
 */
@Entity
@Table(name = "sucursales")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Sucursal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private String nombre;

    @Column(unique = true, nullable = false, length = 255)
    private String direccion;

    @Column(nullable = true)
    private String telefono;

    @Column(nullable = false)
    private String descripcion;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDate fechaCreacion;

    @Column(name = "hora_apertura", nullable = false)
    private LocalTime horaApertura;

    @Column(name = "hora_cierre", nullable = false)
    private LocalTime horaCierre;

    /**
     * Días de la semana en que abre la sucursal. El conversor guarda el conjunto
     * en una sola columna de texto, con los nombres ordenados de lunes a domingo.
     * El conjunto vacío mantiene el significado heredado de "abre todos los días"
     * que aplican {@link #abreElDia(DayOfWeek)} y DiasSemanaUtil.aNombres.
     */
    @Convert(converter = DiasSemanaConverter.class)
    @Column(name = "dias_apertura", length = 120)
    @JsonIgnore
    private Set<DayOfWeek> diasApertura = new HashSet<>();

    @Column(nullable = false)
    private boolean activo = true;

    /**
     * Habilita que el cliente confirme un turno presencialmente en la sucursal,
     * sin iniciar el flujo de Mercado Pago. AppointMee no registra ni verifica
     * el cobro presencial: la gestión queda a cargo de la sucursal.
     */
    @Column(name = "permite_pago_en_local", nullable = false)
    private boolean permitePagoEnLocal = false;


    /** Latitud del punto de atención. Null en sucursales anteriores a la funcionalidad de ubicación. */
    @Column(name = "latitud", nullable = true)
    private Double latitud;

    /** Longitud del punto de atención. Se persiste junto con la latitud y el Place ID, nunca aislada. */
    @Column(name = "longitud", nullable = true)
    private Double longitud;

    /**
     * Identificador de Google Maps que distingue el lugar físico de la sucursal.
     * Se normaliza sin espacios antes de guardarse y solo es único entre activas:
     * al dar de baja la sucursal se pone en null para liberarlo.
     */
    @Column(name = "google_place_id", nullable = true, length = 255)
    private String googlePlaceId;


    /** Foto principal mostrada en los listados; se resuelve contra {@link Imagen#getFotoValida()}. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "imagen_id")
    private Imagen fotoPerfil;

    /** Rubro de la sucursal, persistido como nombre de {@link com.gg.turnlook.features.sucursal.categoria.ECategoria}. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categoria_id")
    private Categoria categoria;

    /** Usuario responsable de la sucursal; las operaciones de configuración exigen este rol. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "empleador_id")
    private Usuario empleador;

    /**
     * Empleados vinculados a la sucursal a través de la tabla puente. Se ignora
     * {@code sucursalesEmpleado} al serializar para no repetir la relación inversa.
     */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "sucursal_empleados",
            joinColumns = @JoinColumn(name = "sucursal_id"),
            inverseJoinColumns = @JoinColumn(name = "usuario_id")
    )
    @JsonIgnoreProperties("sucursalesEmpleado")
    private Set<Usuario> empleados = new HashSet<>();




    /**
     * Fija la fecha de alta al insertar. El constructor de negocio no la recibe:
     * se genera acá para que no dependa del valor enviado por el cliente.
     */
    @PrePersist
    public void prePersist() {
        this.fechaCreacion = LocalDate.now();
    }

    /**
     * Indica si la sucursal atiende ese día de la semana.
     * Sin días configurados se interpreta que abre los siete, para no dejar sin
     * horario a las sucursales creadas antes de que existiera esta configuración.
     *
     * @param dia día a evaluar
     * @return {@code true} si abre ese día
     */
    public boolean abreElDia(DayOfWeek dia) {
        return this.diasApertura == null || this.diasApertura.isEmpty()
                || this.diasApertura.contains(dia);
    }


    /**
     * Detecta cualquier dato de ubicación, aunque sea parcial, para impedir que
     * un cambio de dirección deje una sucursal heredada en ese estado.
     *
     * @return {@code true} si hay latitud, longitud o Place ID con contenido
     */
    public boolean tieneUbicacion() {
        return latitud != null || longitud != null || tienePlaceId();
    }


    /**
     * La ubicación completa exige los tres valores a la vez; el alta y el PATCH
     * nunca persisten una combinación parcial.
     *
     * @return {@code true} si están latitud, longitud y Place ID
     */
    public boolean tieneUbicacionCompleta() {
        return latitud != null && longitud != null && tienePlaceId();
    }


    /**
     * Considera Place ID solo una cadena con contenido; una cadena vacía no
     * identifica un lugar y no debe competir por la unicidad.
     *
     * @return {@code true} si el Place ID es utilizable
     */
    private boolean tienePlaceId() {
        return googlePlaceId != null && !googlePlaceId.isBlank();
    }

    /**
     * Reemplaza los días de apertura por el conjunto indicado. Se modifica la
     * colección existente en lugar de asignar otra para que Hibernate detecte
     * el cambio en la entidad gestionada y actualice la columna convertida.
     *
     * @param dias días de apertura ya convertidos desde la API
     */
    public void setDiasAperturaPorNombre(Set<DayOfWeek> dias) {
        if (this.diasApertura == null) this.diasApertura = new HashSet<>();
        this.diasApertura.clear();
        this.diasApertura.addAll(dias);
    }


    /**
     * Construye una sucursal a partir del alta. No incluye fecha de creación
     * (la asigna {@link #prePersist()}), foto ni ubicación: el servicio las
     * completa después de resolver categoría, empleador y Place ID.
     *
     * @param nombre nombre público de la sucursal
     * @param direccion dirección única de la sucursal
     * @param telefono teléfono opcional
     * @param descripcion descripción pública
     * @param horaApertura hora de inicio de la jornada
     * @param horaCierre hora de fin de la jornada
     * @param categoria categoría persistida resuelta por id
     * @param empleador usuario que administra la sucursal
     */
    public Sucursal(String nombre, String direccion, String telefono, String descripcion, LocalTime horaApertura, LocalTime horaCierre, Categoria categoria, Usuario empleador) {
        this.nombre = nombre;
        this.direccion = direccion;
        this.telefono = telefono;
        this.descripcion = descripcion;
        this.horaApertura = horaApertura;
        this.horaCierre = horaCierre;
        this.categoria = categoria;
        this.empleador = empleador;
    }


}



