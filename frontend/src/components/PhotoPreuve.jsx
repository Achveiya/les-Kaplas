/**
 * Photo de preuve d'une infraction (prise par l'agent à la verbalisation), chargée avec la session de l'agent.
 */
import React, { useEffect, useState } from "react";
import { urlPhoto } from "../infractions";

export default function PhotoPreuve({ infractionId, hauteur = 180 }) {
  const [url, setUrl] = useState(null);
  const [echec, setEchec] = useState(false);

  useEffect(() => {
    let annule = false;
    let adresse = null;
    urlPhoto(infractionId)
      .then((lue) => {
        adresse = lue;
        if (annule) URL.revokeObjectURL(lue);
        else setUrl(lue);
      })
      .catch(() => !annule && setEchec(true));
    return () => {
      annule = true;
      if (adresse) URL.revokeObjectURL(adresse);
    };
  }, [infractionId]);

  if (echec) return <p style={{ margin: 0, fontSize: 13, color: "#6b7280" }}>Photo indisponible.</p>;
  if (!url) return <div className="sta-squelette" style={{ height: hauteur, borderRadius: 8 }} role="status" aria-label="Chargement de la photo" />;
  return (
    <a href={url} target="_blank" rel="noreferrer" title="Ouvrir la photo en grand">
      <img src={url} alt="Photo prise par l'agent au moment de la verbalisation" style={{ display: "block", width: "100%", maxHeight: hauteur, objectFit: "cover", borderRadius: 8 }} />
    </a>
  );
}
