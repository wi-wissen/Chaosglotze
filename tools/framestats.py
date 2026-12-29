"""Reads `dumpsys gfxinfo <pkg> framestats` and prints the main thread's time per frame (input to end of drawing)."""
import sys

rows, header = [], None
for line in sys.stdin:
    cells = line.strip().rstrip(",").split(",")
    if cells[0] == "Flags":
        header = cells
    elif header and len(cells) == len(header) and cells[0] == "0":
        r = dict(zip(header, map(int, cells)))
        rows.append((r["SyncQueued"] - r["HandleInputStart"]) / 1e6)
rows = sorted(set(rows))
if rows:
    at = lambda q: rows[min(len(rows) - 1, int(len(rows) * q))]
    print(f"{sys.argv[1]:26} frames {len(rows):4}  median {at(.5):6.1f} ms  90% {at(.9):6.1f} ms  longest {rows[-1]:6.1f} ms  over 16 ms: {sum(x > 16 for x in rows)}")
