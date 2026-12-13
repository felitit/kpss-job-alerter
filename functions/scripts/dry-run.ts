// Canlı sitelere gider, Firestore'a DOKUNMAZ; eşleşen ilanları yazdırır.
import { runScan } from "../src/scan.js";
import { sources } from "../src/sources/index.js";

runScan(null, sources).then((reports) => console.table(reports));
