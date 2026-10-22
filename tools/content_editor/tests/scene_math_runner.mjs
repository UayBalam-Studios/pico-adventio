// Runs static/js/scene_math.js in node for tests/test_scene_math.py: reads {"calls": [[name, ...args], ...]} from stdin
// and prints the results as JSON. The module is imported from a data: URL, so it loads as an ES module without a
// package.json, on any OS.
import { readFileSync } from "node:fs";

const source = readFileSync(new URL("../static/js/scene_math.js", import.meta.url), "utf8");
const math = await import(`data:text/javascript;base64,${Buffer.from(source).toString("base64")}`);
const { calls } = JSON.parse(readFileSync(0, "utf8"));
process.stdout.write(JSON.stringify(calls.map(([name, ...args]) => math[name](...args))));
