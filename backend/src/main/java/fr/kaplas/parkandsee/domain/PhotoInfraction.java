package fr.kaplas.parkandsee.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Photo prise par l'agent au moment de verbaliser : preuve de l'infraction (retour des enseignants). Une photo par
 * infraction au plus ; une nouvelle photo remplace la précédente. Elle est dans sa propre table pour que la liste des
 * infractions ne charge pas les images.
 */
@Entity
@Table(name = "photo_infraction")
public class PhotoInfraction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "infraction_id", nullable = false, unique = true)
    private Infraction infraction;

    // bytea : PostgreSQL et H2 en mode PostgreSQL (pas de @Lob, qui donnerait un « oid » PostgreSQL).
    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] contenu;

    @Column(name = "type_contenu", nullable = false, length = 30)
    private String typeContenu;

    @Column(name = "prise_le", nullable = false)
    private LocalDateTime priseLe;

    protected PhotoInfraction() {
    }

    public PhotoInfraction(Infraction infraction, byte[] contenu, String typeContenu, LocalDateTime priseLe) {
        this.infraction = infraction;
        remplacer(contenu, typeContenu, priseLe);
    }

    public void remplacer(byte[] contenu, String typeContenu, LocalDateTime priseLe) {
        this.contenu = contenu;
        this.typeContenu = typeContenu;
        this.priseLe = priseLe;
    }

    public Long getId() { return id; }
    public Infraction getInfraction() { return infraction; }
    public byte[] getContenu() { return contenu; }
    public String getTypeContenu() { return typeContenu; }
    public LocalDateTime getPriseLe() { return priseLe; }
}
