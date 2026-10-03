import tkinter as tk
from tkinter import ttk
from enum import Enum
from typing import List, Dict

# --- MODÈLE ---
class StatutPlace(Enum):
    LIBRE = "#4CAF50"    # Vert
    OCCUPEE = "#E53935"  # Rouge

class Place:
    def __init__(self, id_place: str, x: int, y: int, w: int = 50, h: int = 35, occupee: bool = False):
        self.id_place = id_place
        self.statut = StatutPlace.OCCUPEE if occupee else StatutPlace.LIBRE
        self.x = x
        self.y = y
        self.w = w
        self.h = h

    def basculer_etat(self):
        if self.statut == StatutPlace.LIBRE:
            self.statut = StatutPlace.OCCUPEE
        else:
            self.statut = StatutPlace.LIBRE

class Parking:
    def __init__(self, id_parking: str, nom: str):
        self.id_parking = id_parking
        self.nom = nom
        self.places: List[Place] = []

    def ajouter_place(self, place: Place):
        self.places.append(place)

    @property
    def nb_libres(self) -> int:
        return sum(1 for p in self.places if p.statut == StatutPlace.LIBRE)

    @property
    def total(self) -> int:
        return len(self.places)


# --- FABRIQUE DE PARKINGS ---
def creer_jeu_de_donnees() -> Dict[str, Parking]:
    parkings = {}

    # 1. PARKING PRINCIPAL
    p1 = Parking("P1", "Parking 1 - Principal")
    for row in range(3):
        for col in range(2):
            p1.ajouter_place(Place(f"H-{row*2+col+1}", 130 + col*65, 80 + row*45, 60, 40))
    for i in range(3):
        p1.ajouter_place(Place(f"G-{i+1}", 20, 220 + i*50, 65, 40, occupee=(i == 2)))
        p1.ajouter_place(Place(f"D-{i+1}", 300, 220 + i*50, 65, 40, occupee=(i == 0)))
    for i in range(6):
        p1.ajouter_place(Place(f"B-{i+1}", 20 + i*58, 440, 52, 45, occupee=(i == 2)))
    parkings[p1.id_parking] = p1

    # 2. PARKING CENTRE VILLE
    p2 = Parking("P2", "Parking 2 - Centre Ville")
    for row in range(4):
        for col in range(4):
            x_offset = 30 if col < 2 else 90
            p2.ajouter_place(Place(f"A-{row*4+col+1}", 50 + col*60 + x_offset, 100 + row*55, 55, 45, occupee=(row + col) % 3 == 0))
    parkings[p2.id_parking] = p2

    # 3. PARKING GARE
    p3 = Parking("P3", "Parking 3 - Gare Express")
    for i in range(8):
        p3.ajouter_place(Place(f"G1-{i+1}", 20 + (i % 4) * 85, 120 + (i // 4) * 90, 75, 50, occupee=i % 2 == 0))
    for i in range(8):
        p3.ajouter_place(Place(f"G2-{i+1}", 20 + (i % 4) * 85, 320 + (i // 4) * 90, 75, 50, occupee=i % 3 == 0))
    parkings[p3.id_parking] = p3

    return parkings


# --- INTERFACE GRAPHIQUE ---
class ApplicationGestionnaire:
    def __init__(self, root, parkings: Dict[str, Parking]):
        self.root = root
        self.parkings = parkings
        self.liste_ids = list(parkings.keys())
        self.index_actuel = 0

        self.root.title("Plateforme de Gestion des Parkings")
        self.root.geometry("420x600")
        self.root.configure(bg="#2c2c2c")

        # BARRE DE NAVIGATION
        nav_frame = tk.Frame(root, bg="#1e1e1e", pady=8)
        nav_frame.pack(fill=tk.X)

        self.btn_prev = tk.Button(nav_frame, text="◀ Precedent", command=self.parking_precedent, bg="#444", fg="white", bd=0, padx=8)
        self.btn_prev.pack(side=tk.LEFT, padx=10)

        self.combo_var = tk.StringVar()
        self.combo = ttk.Combobox(nav_frame, textvariable=self.combo_var, state="readonly", width=22)
        self.combo['values'] = [p.nom for p in self.parkings.values()]
        self.combo.bind("<<ComboboxSelected>>", self.on_select_combo)
        self.combo.pack(side=tk.LEFT, expand=True)

        self.btn_next = tk.Button(nav_frame, text="Suivant ▶", command=self.parking_suivant, bg="#444", fg="white", bd=0, padx=8)
        self.btn_next.pack(side=tk.RIGHT, padx=10)

        # CANVAS
        self.canvas = tk.Canvas(root, bg="#3a3a3a", highlightthickness=0)
        self.canvas.pack(fill=tk.BOTH, expand=True, padx=10, pady=10)
        self.canvas.bind("<Button-1>", self.on_click)

        # BARRE D'INFORMATIONS
        self.label_info = tk.Label(root, text="", fg="white", bg="#2c2c2c", font=("Arial", 11, "bold"))
        self.label_info.pack(pady=8)

        self.mettre_a_jour_affichage()

    @property
    def parking_courant(self) -> Parking:
        id_p = self.liste_ids[self.index_actuel]
        return self.parkings[id_p]

    def parking_suivant(self):
        self.index_actuel = (self.index_actuel + 1) % len(self.liste_ids)
        self.mettre_a_jour_affichage()

    def parking_precedent(self):
        self.index_actuel = (self.index_actuel - 1) % len(self.liste_ids)
        self.mettre_a_jour_affichage()

    def on_select_combo(self, event):
        nom_selectionne = self.combo_var.get()
        for idx, p_id in enumerate(self.liste_ids):
            if self.parkings[p_id].nom == nom_selectionne:
                self.index_actuel = idx
                break
        self.mettre_a_jour_affichage()

    def mettre_a_jour_affichage(self):
        p = self.parking_courant
        self.combo_var.set(p.nom)
        self.canvas.delete("all")

        # Route du haut
        self.canvas.create_rectangle(0, 0, 400, 35, fill="#1e1e1e", outline="")
        self.canvas.create_line(0, 18, 400, 18, fill="white", dash=(8, 8), width=2)

        # Flèches
        self.canvas.create_text(40, 50, text="⬇", fill="#4CAF50", font=("Arial", 20, "bold"))
        self.canvas.create_text(360, 50, text="⬆", fill="#E53935", font=("Arial", 20, "bold"))

        # Dessin des places
        for place in p.places:
            self.canvas.create_rectangle(
                place.x, place.y, place.x + place.w, place.y + place.h,
                fill=place.statut.value, outline="white", width=2
            )
            self.canvas.create_text(
                place.x + place.w/2, place.y + place.h/2,
                text=place.id_place, fill="white", font=("Arial", 8, "bold")
            )

        self.label_info.config(text=f"{p.nom}\nPlaces libres : {p.nb_libres} / {p.total}")

    def on_click(self, event):
        p = self.parking_courant
        for place in p.places:
            if place.x <= event.x <= place.x + place.w and place.y <= event.y <= place.y + place.h:
                place.basculer_etat()
                self.mettre_a_jour_affichage()
                break


if __name__ == "__main__":
    root = tk.Tk()
    donnees_parkings = creer_jeu_de_donnees()
    app = ApplicationGestionnaire(root, donnees_parkings)
    root.mainloop()