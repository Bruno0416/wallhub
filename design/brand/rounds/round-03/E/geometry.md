# Round 3 geometry: fillets (shared by p1, p2, p3)

Everything from round-01/E (safe-zone fitted) is unchanged: scale 0.92, pivot (40.87, 75.37), swatch 17.48 x 46, end radius 8.74 (= half width), step 24 deg from -6 deg, constant gap 2.76 between swatches, hub circle r 4.97 at the pivot. Only the hard corners were softened.

## Fillet construction (analytic, no booleans or curve fitting)
- Each rear swatch is a rounded rectangle cut by a straight edge parallel to its neighbour (offset by the gap). Its outline is a clockwise chain of lines and arcs plus the cut line.
- Every join where the tangent direction jumps (cut line meets the end cap at the top, and cut line meets the swatch side or lower cap at the tip near the pivot) gets a circular fillet of radius **r = 2.0** (one value everywhere).
- Fillet centre: the intersection of the two curves offset inward by r (line offset = parallel line; arc offset = concentric arc of radius R - r), choosing the root nearest the original corner. Tangent points are the foot of the perpendicular from that centre onto each primitive. The two primitives are trimmed to the tangent points and a tangent arc of radius 2.0 is inserted (SVG `A2 2 0 0 1`).
- If a tangent point falls outside a primitive (the short lower cap piece at each tip), that piece is dropped and the fillet is computed against the next primitive (the straight swatch side). This is why each tip now ends in a 2.0 round cap on the swatch side line instead of a sharp point; the tips are about 6 units shorter than before.
- The cut lines are not moved, so the gap along every straight edge stays exactly 2.76. Only at the rounded tips does the gap open slightly. The front swatch has no hard corners and is unchanged.
- With r = 0 the generator reproduces the round-01 paths exactly (verified).
- Rejected: r 1.5 (tips still read pointed at small sizes) and r 2.5 (tips become blunt and the fan loses its taper).

## Measurements
Raster measurement (rsvg-convert at 1080 px, every pixel with alpha > 50 %): **max radius from (54,54) = 31.86 dp** (limit 33; round-01 was 31.9). Pixel centroid (54.6, 54.2), a little more centred than before because the retracted tips removed weight from the upper left.
