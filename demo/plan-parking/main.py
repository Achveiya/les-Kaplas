from enum import Enum
from typing import List, Optional

class StatutPlace(Enum):
    LIBRE = "verte"
    OCCUPEE = "rouge"
    RESERVEE = "orange"

class Place:
    def __init__(self, id_place: str, x: int = 0, y: int = 0):
        self.id_place = id_place
        self.statut = StatutPlace.LIBRE
        self.vehicule_immatriculation: Optional[str] = None
        self.x = x
        self.y = y

    def garer_vehicule(self, immatriculation: str):
        self.statut = StatutPlace.OCCUPEE
        self.vehicule_immatriculation = immatriculation

    def liberer(self):
        self.statut = StatutPlace.LIBRE
        self.vehicule_immatriculation = None

class Zone:
    def __init__(self, nom_zone: str):
        self.nom_zone = nom_zone
        self.places: List[Place] = []

    def ajouter_place(self, place: Place):
        self.places.append(place)

class Parking:
    def __init__(self, id_parking: str, nom: str):
        self.id_parking = id_parking
        self.nom = nom
        self.zones: List[Zone] = []

    def ajouter_zone(self, zone: Zone):
        self.zones.append(zone)

    @property
    def places_totales(self) -> int:
        return sum(len(zone.places) for zone in self.zones)

    @property
    def places_libres(self) -> int:
        return sum(
            1 for zone in self.zones 
            for p in zone.places 
            if p.statut == StatutPlace.LIBRE
        )

    def afficher_etat(self):
        print(f"\n=== ÉTAT DU PARKING : {self.nom} ===")
        print(f"Places libres : {self.places_libres} / {self.places_totales}")
        for zone in self.zones:
            print(f"\n--- {zone.nom_zone} ---")
            for place in zone.places:
                etat = "LIBRE" if place.statut == StatutPlace.LIBRE else f"OCCUPÉE ({place.vehicule_immatriculation})"
                print(f"  Place {place.id_place} : {etat}")

class GestionnaireParkings:
    def __init__(self):
        self.parkings: dict[str, Parking] = {}

    def ajouter_parking(self, parking: Parking):
        self.parkings[parking.id_parking] = parking

    def obtenir_parking(self, id_parking: str) -> Optional[Parking]:
        return self.parkings.get(id_parking)


# --- EXÉCUTION / TEST DU CODE ---
if __name__ == "__main__":
    # 1. Création du gestionnaire et du parking
    gestionnaire = GestionnaireParkings()
    p1 = Parking("P1", "Parking Principal")

    # 2. Création des zones (selon ton image)[cite: 1]
    zone_haut = Zone("Bloc Haut (6 places)")
    for i in range(1, 7):
        zone_haut.ajouter_place(Place(f"H-{i}"))

    zone_gauche = Zone("Rangée Gauche (3 places)")
    for i in range(1, 4):
        zone_gauche.ajouter_place(Place(f"G-{i}"))

    zone_droite = Zone("Rangée Droite (3 places)")
    for i in range(1, 4):
        zone_droite.ajouter_place(Place(f"D-{i}"))

    zone_bas = Zone("Rangée Bas (6 places)")
    for i in range(1, 7):
        zone_bas.ajouter_place(Place(f"B-{i}"))

    # 3. Assemblage
    p1.ajouter_zone(zone_haut)
    p1.ajouter_zone(zone_gauche)
    p1.ajouter_zone(zone_droite)
    p1.ajouter_zone(zone_bas)
    gestionnaire.ajouter_parking(p1)

    # 4. Premier affichage (parking vide)
    p1.afficher_etat()

    # 5. Simulation : une voiture se gare sur la place G-3 (comme sur le schéma)[cite: 1]
    print("\n>>> Une voiture (AA-123-BB) se gare sur la place G-3...")
    zone_gauche.places[2].garer_vehicule("AA-123-BB")

    # 6. Deuxième affichage pour vérifier le changement
    p1.afficher_etat()