# B v3 - Sliding slabs

## Idea
A different reading of "layers sliding": three identical slanted slabs (rounded parallelograms) stacked with a constant gap and stepped diagonally, like pages or tiles sliding apart.

## Changes vs round 1 / answer to the feedback
- No curves to wobble: each slab is a four-corner polygon with four equal true circular fillets (SVG arc commands). Straight edges are truly straight, corners are exactly one radius.
- Slabs are exact translated copies (offset -8, 0, +8 horizontally, pitch 19.5), so gaps and slide are mechanically identical.
- Gives up the S wave in exchange for a more confident, graphic stroke.

## Palette
#14111F background, #FF7A59 / #B04DFF / #5B6CFF (round-1 palette).

## Construction
Slab 40 x 13 with a 9 unit lean (about 35 degrees), corner fillet radius 4.5, computed analytically (tangent points and centres from the corner angles). Uniform scale 0.944 (re-fitted to 32.7). Raster-measured max radius: 32.71 colour, 32.63 mono. Bounds x 27.2-80.8, y 29.5-78.5.

## Strengths
Cleanest geometry, best use of the safe circle, strong stepped silhouette that survives at 16 px.

## Risks
Furthest from round 1 (the S flow is gone), and it resembles a stylised "E"/menu or generic stacked-bars logo; the lean reads as motion/speed rather than wallpaper.
