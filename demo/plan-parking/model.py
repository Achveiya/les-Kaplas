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
        # Coordonnées optionnelles pour le rendu 2D
        self.x = x
        self.y = y

    def garer_vehicule(self, immatriculation: str):
        self.statut = StatutPlace.OCCUPEE
        self.vehicule_immatriculation = immatriculation

    def liberer(self):
        self.statut = StatutPlace.LIBRE
        self.vehicule_immatriculation = None

class Zone:
    """Représente un bloc de places (ex: bloc haut de 6 places, rangée du bas...)"""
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

class GestionnaireParkings:
    """Super-structure pour gérer un ensemble de plusieurs parkings"""
    def __init__(self):
        self.parkings: dict[str, Parking] = {}

    def ajouter_parking(self, parking: Parking):
        self.parkings[parking.id_parking] = parking

    def obtenir_parking(self, id_parking: str) -> Optional[Parking]:
        return self.parkings.get(id_parking)
    
