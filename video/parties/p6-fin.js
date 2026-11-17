import { pause, urlCarton } from "../lib.js";

export default async function fin(partie) {
  await partie.page.goto(urlCarton("retours.html"));
  await pause(6500);
  await partie.page.goto(urlCarton("fin.html"));
  await pause(4000);
}
