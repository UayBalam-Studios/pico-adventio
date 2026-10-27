// Runs a no-import module of static/js in node for the tests (tests/test_scene_math.py, tests/test_room_math.py): reads
// {"calls": [[name, ...args], ...]} from stdin and prints the results as JSON. The module is the first argument
// (scene_math.js when there's none). It's imported from a data: URL, so it loads as an ES module without a package.json,
// on any OS.
import { readFileSync } from "node:fs";

const name = process.argv[2] || "scene_math.js";
const source = readFileSync(new URL(`../static/js/${name}`, import.meta.url), "utf8");
const math = await import(`data:text/javascript;base64,${Buffer.from(source).toString("base64")}`);
const { calls } = JSON.parse(readFileSync(0, "utf8"));
process.stdout.write(JSON.stringify(calls.map(([fn, ...args]) => math[fn](...args))));
