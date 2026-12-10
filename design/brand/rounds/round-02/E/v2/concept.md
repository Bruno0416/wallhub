# Candidate E round 2, v2: Hand of tall cards

## Idea
A symmetric, upright fan of five tall portrait cards, like a hand of cards or a stack of phone wallpapers; the fifth (front) card is near-white, which cuts the hue count to four.

## Changed vs the original (round-01/E)
Five blades instead of four, symmetric 72 deg opening instead of a lopsided quarter fan; large inner radius so the blades read as portrait cards, not petals; no hub; near-white card added; corner radius smaller (card, not pill).

## Palette
Background #1E1640; #4FD8E8, #FFC24D, #FF6A5C, #B8A1FF, #F4F0FF.

## Construction
All blades are annular sectors about one pivot (inner radius r0, outer radius R, angular width, uniform angular gap), with a large fillet on the outer corners and a small one on the inner corners. Generated analytically: fillets are exact tangent arcs; the whole mark is then scaled and translated so its minimum enclosing circle is centred on (54,54). Parameters: r0 26, R 64, blade 11.5 deg, step 15 deg, outer fillet 4, inner fillet 1.2 (scale about 0.91).
Fill-only, no strokes, ~7 nodes per blade, 2-decimal coordinates. Mono layer uses the same paths in #000 with the real gaps.

## Safe zone
Max distance of any foreground point from (54,54): 32.6 (limit 33), measured on densely sampled outlines. Enclosing circle centred, so the mark is optically centred in circular masks.

## Strengths
Reads as wallpapers/portrait screens, not paint chips; symmetric and calm; best optical centring; five blades give rhythm.

## Risks
Can read as a peacock tail, shell or accordion; the symmetric layout is less unique than the original diagonal silhouette; narrow blades (about 5 to 12 units) get thin at 16-24 px; mark is wide and short (about 62 x 36).
