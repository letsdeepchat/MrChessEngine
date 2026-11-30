#!/usr/bin/env python3
"""Filters the Lichess puzzle database (CC0, https://database.lichess.org/#puzzles) down to the
skill-tier set bundled with the app (ratings below 2500; the 2500+ set is puzzles_gm.csv).
Reads the CSV on stdin, writes the resource CSV to argv[1].

Kept: rating deviation <= 90, popularity >= 80, >= 1000 plays, at least one move for the solver.
Up to PER_BAND puzzles per 100-point band from 400 to 2499, most-played first, so every tier
(Beginner < 1000, Intermediate 1000-1399, Expert 1400-1999, Master/IM 2000-2399, GM 2400+) is covered.
"""
import csv, sys, collections

PER_BAND = 75
LOW, HIGH = 400, 2500
bands = collections.defaultdict(list)
reader = csv.reader(sys.stdin)
header = next(reader)
idx = {h: i for i, h in enumerate(header)}
for row in reader:
    try:
        rating = int(row[idx["Rating"]]); rd = int(row[idx["RatingDeviation"]])
        pop = int(row[idx["Popularity"]]); plays = int(row[idx["NbPlays"]])
    except (ValueError, IndexError):
        continue
    moves = row[idx["Moves"]].split()
    if rating < LOW or rating >= HIGH or rd > 90 or pop < 80 or plays < 1000 or len(moves) < 2:
        continue
    band = rating // 100 * 100
    b = bands[band]
    b.append((plays, row[idx["PuzzleId"]], row[idx["FEN"]], " ".join(moves), rating, row[idx["Themes"]]))
    if len(b) > PER_BAND * 4:
        b.sort(reverse=True); del b[PER_BAND:]

out = []
for band in sorted(bands):
    b = sorted(bands[band], reverse=True)[:PER_BAND]
    out += b
    print(f"band {band}: {len(b)}", file=sys.stderr)
out.sort(key=lambda r: r[4])
with open(sys.argv[1], "w", newline="") as f:
    w = csv.writer(f, lineterminator="\n")
    w.writerow(["id", "fen", "moves", "rating", "themes"])
    for plays, pid, fen, moves, rating, themes in out:
        w.writerow([pid, fen, moves, rating, themes])
print(f"total {len(out)}", file=sys.stderr)
