/**
 * « Votre véhicule : Moyen · Clio, 208, Golf » ; un clic ouvre le choix du gabarit (grille de six, comme Zenpark).
 * Le choix sert au plan des places, qui dit si chaque place est adaptée.
 */
import React, { useRef } from "react";
import { GABARITS, choisirGabarit, useGabarit } from "../gabarit";
import { theme } from "../theme";

export default function SelecteurGabarit({ style }) {
  const gabarit = useGabarit();
  const dialogue = useRef(null);

  function choisir(code) {
    choisirGabarit(code);
    dialogue.current?.close();
  }

  return (
    <>
      <style>{STYLES}</style>
      <button type="button" className="gab-puce" style={style} onClick={() => dialogue.current?.showModal()}>
        <span>Votre véhicule</span>
        <strong>{gabarit.libelle}</strong>
        <small>{gabarit.exemples.join(", ")}</small>
      </button>
      <dialog ref={dialogue} className="gab-dialogue" aria-labelledby="gab-titre">
        <div className="gab-tete">
          <h2 id="gab-titre">Type de véhicule</h2>
          <button type="button" onClick={() => dialogue.current?.close()} aria-label="Fermer">
            Fermer
          </button>
        </div>
        <div className="gab-grille">
          {GABARITS.map((g) => (
            <button key={g.code} type="button" aria-pressed={g.code === gabarit.code} onClick={() => choisir(g.code)}>
              <strong>{g.libelle}</strong>
              <small>{g.exemples.join(" · ")}</small>
            </button>
          ))}
        </div>
      </dialog>
    </>
  );
}

const STYLES = `
  .gab-puce {
    display: flex; align-items: baseline; gap: 6px; flex-wrap: wrap; width: 100%; box-sizing: border-box; padding: 10px 14px;
    border: 1px solid ${theme.borderStrong}; border-radius: 12px; background: ${theme.surface}; color: ${theme.ink};
    font: inherit; text-align: left; cursor: pointer;
  }
  .gab-puce span { font-size: 13px; color: ${theme.muted}; }
  .gab-puce strong { font-size: 14.5px; }
  .gab-puce small { font-size: 13px; color: ${theme.muted}; }
  .gab-puce:focus-visible, .gab-grille button:focus-visible { outline: 2px solid ${theme.accent}; outline-offset: 2px; }
  .gab-dialogue { width: min(460px, calc(100vw - 32px)); padding: 20px; border: 0; border-radius: 16px; color: ${theme.ink}; }
  .gab-dialogue::backdrop { background: rgba(18, 21, 28, 0.4); }
  .gab-tete { display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px; }
  .gab-tete h2 { margin: 0; font-size: 17px; }
  .gab-tete button { border: 0; background: none; color: ${theme.muted}; font: inherit; font-size: 14px; cursor: pointer; }
  .gab-grille { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
  .gab-grille button {
    display: flex; flex-direction: column; gap: 4px; padding: 14px 12px; border: 1px solid ${theme.border}; border-radius: 12px;
    background: ${theme.surface}; color: ${theme.ink}; font: inherit; text-align: left; cursor: pointer;
  }
  .gab-grille button[aria-pressed="true"] { border-color: ${theme.accent}; box-shadow: inset 0 0 0 1px ${theme.accent}; }
  .gab-grille strong { font-size: 15px; }
  .gab-grille small { font-size: 12.5px; color: ${theme.muted}; }
`;
