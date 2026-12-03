package com.gg.turnlook.features.solicitud.empleador;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Ubicación propuesta dentro de una solicitud de empleador.
 *
 * No es una Sucursal: solo se guarda para que el administrador evalúe el lugar.
 * No da de alta sucursales ni consulta Google Places desde el backend; el
 * frontend envía los datos ya obtenidos de Places.
 */
@Entity
@Table(name = "solicitudes_empleador_ubicaciones")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UbicacionSolicitud {

    /** Identificador generado por la base de datos. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Dirección formulada por Places, de hasta 500 caracteres. */
    @Column(nullable = false, length = 500)
    private String direccion;

    /** Latitud del lugar, validada entre -90 y 90 en el servicio y el DTO. */
    @Column(nullable = false)
    private Double latitud;

    /** Longitud del lugar, validada entre -180 y 180 en el servicio y el DTO. */
    @Column(nullable = false)
    private Double longitud;

    /** Identificador de Places usado para construir la URL pública de Maps. */
    @Column(name = "google_place_id", nullable = false, length = 255)
    private String googlePlaceId;

    /** Solicitud a la que pertenece; obligatoria y excluida de equals/toString. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "solicitud_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_solicitudes_empleador_ubicaciones_solicitud"))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private SolicitudEmpleador solicitud;

    /**
     * Crea una ubicación a partir de los datos devueltos por Places.
     *
     * @param direccion dirección del lugar
     * @param latitud latitud del lugar
     * @param longitud longitud del lugar
     * @param googlePlaceId identificador del lugar en Google Places
     */
    public UbicacionSolicitud(String direccion, Double latitud, Double longitud,
                              String googlePlaceId) {
        this.direccion = direccion;
        this.latitud = latitud;
        this.longitud = longitud;
        this.googlePlaceId = googlePlaceId;
    }

}
