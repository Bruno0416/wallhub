# C round 2 - v1 "Pinwheel, refined"

**Idea.** The owner's favourite, kept in spirit: four lens petals (coral, amber, periwinkle, mint) around an empty centre whose
negative space is a four-point star with concave sides. Dark violet background `#1A1627`. No hub dot, fully 4-fold symmetric.

**What changed.** Each petal is the intersection of two circles of radius 29.4 centred on opposite corners of its square (as
before), but the square is now offset 2.4 from the axes (gap 4.8) and sized so the petal bulge and tips stay inside the 66 dp
safe circle (the original overshot at the corners). Tips are not pre-rounded: fewer nodes, sharper star. The star keeps
legible at 24-48 px (checked in small-sizes.png).

**Palette.** `#FF6B5A` coral, `#FFC23D` amber, `#6C7BFF` periwinkle, `#2FD0A6` mint; bg `#1A1627`.

**Construction.** 4 paths, 2 arcs each (12 nodes). Centre (54,54), gap g=2.4, petal radius s=29.4. Tips on the axes. Mono: same
four paths, `#000`, gaps are real gaps.

**Max radius.** 32.88 (limit 33).

**Strengths.** Closest to what the owner liked; simplest; strong silhouette; mono version holds.

**Risks.** Highest similarity risk of the three: four-colour petal pinwheels exist, and the negative star plus a coloured
disc silhouette can read as an "AI sparkle". Ownership relies on the lens petal and the colour set, not on a new form.
