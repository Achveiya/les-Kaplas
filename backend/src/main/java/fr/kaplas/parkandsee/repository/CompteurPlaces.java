package fr.kaplas.parkandsee.repository;

/** Projection : nombre de places (total et libres) pour un parking ou une zone donnés par {@code getCle()}. */
public interface CompteurPlaces {

    Long getCle();

    Long getTotal();

    Long getLibres();
}
