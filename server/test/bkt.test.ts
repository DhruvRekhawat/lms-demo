import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import { type ItemType, loadParams, replay, update } from "../src/bkt.js";

const contentDir = fileURLToPath(new URL("../../../content/", import.meta.url));
const params = loadParams(contentDir + "bkt_params.json");

interface Vector {
  name: string;
  answers: { itemType: ItemType; correct: boolean; hintsUsed: number }[];
  expected: number[];
}

const { tolerance, vectors } = JSON.parse(readFileSync(contentDir + "bkt_vectors.json", "utf8")) as { tolerance: number; vectors: Vector[] };

test("the server's BKT reproduces every shared vector (same numbers as the phone)", () => {
  assert.ok(vectors.length >= 5);
  for (const v of vectors) {
    let p = params.pInit;
    v.answers.forEach((a, i) => {
      p = update(params, p, a.correct, a.itemType, a.hintsUsed);
      assert.ok(Math.abs(p - v.expected[i]!) <= tolerance, `${v.name}, answer ${i + 1}: ${p} vs ${v.expected[i]}`);
    });
  }
});

test("replay keeps students and topics apart", () => {
  const m = replay(params, [
    { studentId: "a", topic: "t1", itemType: "mcq", correct: true, hintsUsed: 0 },
    { studentId: "b", topic: "t1", itemType: "mcq", correct: false, hintsUsed: 0 },
    { studentId: "a", topic: "t2", itemType: "numeric", correct: false, hintsUsed: 0 },
  ]);
  assert.ok(m.get("a")!.get("t1")! > params.pInit);
  assert.ok(m.get("b")!.get("t1")! < params.pInit);
  assert.ok(m.get("a")!.get("t2")! < params.pInit);
  assert.equal(m.get("b")!.get("t2"), undefined);
});
