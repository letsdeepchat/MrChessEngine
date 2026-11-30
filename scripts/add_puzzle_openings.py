#!/usr/bin/env python3
"""Adds an `openings` column (Lichess OpeningTags of the puzzle's source game) to the bundled puzzle
CSVs, keeping exactly the same puzzles. Reads the Lichess puzzle database CSV (CC0,
https://database.lichess.org/#puzzles) on stdin; argv[1:] are the resource CSVs to update in place.
The app shows the opening as context above each puzzle (and falls back to its opening book).
"""
import csv, sys

paths = sys.argv[1:]
tables = {}
wanted = set()
for p in paths:
    with open(p, newline="") as f:
        rows = list(csv.reader(f))
    header, body = rows[0][:5], [r[:5] for r in rows[1:]]
    tables[p] = (header, body)
    wanted.update(r[0] for r in body)

openings = {}
reader = csv.reader(sys.stdin)
idx = {h: i for i, h in enumerate(next(reader))}
for row in reader:
    pid = row[idx["PuzzleId"]]
    if pid in wanted:
        openings[pid] = row[idx["OpeningTags"]] if len(row) > idx["OpeningTags"] else ""

for p, (header, body) in tables.items():
    with open(p, "w", newline="") as f:
        w = csv.writer(f, lineterminator="\n")
        w.writerow(header + ["openings"])
        for r in body:
            w.writerow(r + [openings.get(r[0], "")])
    tagged = sum(1 for r in body if openings.get(r[0]))
    print(f"{p}: {len(body)} puzzles, {tagged} with an opening", file=sys.stderr)
