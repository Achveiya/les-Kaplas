package fr.kaplas.parkandsee.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;

/**
 * US12 - Relevé de l'occupation d'une zone à un instant donné, pris à intervalle régulier par
 * {@code HistorisationOccupation} : l'historique ainsi constitué permet au gestionnaire de suivre l'occupation dans
 * le temps. {@code place.statut} reste la source de vérité en temps réel ; le relevé en est une photo.
 *
 * <ul>
 *   <li>Un relevé par zone et par passage : tous les relevés d'un même passage portent la même {@code dateReleve},
 *       ce qui permet d'additionner les zones d'un parking instant par instant.</li>
 *   <li>Les nombres de places sont recopiés (et non recalculés à la lecture) : l'historique ne change pas si des
 *       places sont ajoutées ou retirées ensuite.</li>
 * </ul>
 *
 * Index : (zone, date) pour l'unicité d'un relevé par passage, (date) pour lire une période.
 */
@Entity
@Table(name = "releve_occupation",
        uniqueConstraints = @UniqueConstraint(columnNames = {"zone_id", "date_releve"}),
        indexes = @Index(name = "idx_releve_occupation_date", columnList = "date_releve"))
public class ReleveOccupation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "zone_id", nullable = false)
    private Zone zone;

    /** Instant du passage, à la minute. */
    @Column(name = "date_releve", nullable = false)
    private LocalDateTime dateReleve;

    /** Nombre total de places de la zone, hors service comprises. */
    @Column(nullable = false)
    private int places;

    @Column(nullable = false)
    private int libres;

    @Column(nullable = false)
    private int occupees;

    @Column(nullable = false)
    private int reservees;

    @Column(name = "hors_service", nullable = false)
    private int horsService;

    protected ReleveOccupation() {
    }

    public ReleveOccupation(Zone zone, LocalDateTime dateReleve, int libres, int occupees, int reservees,
                            int horsService) {
        this.zone = zone;
        this.dateReleve = dateReleve;
        this.libres = libres;
        this.occupees = occupees;
        this.reservees = reservees;
        this.horsService = horsService;
        this.places = libres + occupees + reservees + horsService;
    }

    public Long getId() { return id; }
    public Zone getZone() { return zone; }
    public LocalDateTime getDateReleve() { return dateReleve; }
    public int getPlaces() { return places; }
    public int getLibres() { return libres; }
    public int getOccupees() { return occupees; }
    public int getReservees() { return reservees; }
    public int getHorsService() { return horsService; }
}
