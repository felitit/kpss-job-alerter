import type { Source } from "../types.js";
import { iskur } from "./iskur.js";
import { kariyerKapisi } from "./kariyerkapisi.js";
import { resmiGazete } from "./resmigazete.js";

export const sources: Source[] = [kariyerKapisi, resmiGazete, iskur];
