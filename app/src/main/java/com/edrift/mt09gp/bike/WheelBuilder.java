package com.edrift.mt09gp.bike;

/**
 * Procedural MT-09 wheel, centred on the axle at the origin with the axle
 * along X, so the renderer can spin it about X and place it at
 * (0, 0.31, -0.72) front / (0, 0.31, +0.72) rear.
 * Brake discs and calipers live in the bike mesh (see BikeFactory).
 */
final class WheelBuilder {

    private WheelBuilder() {
    }

    static MeshData build(boolean front, int colourArgb, int gen, boolean wet) {
        MeshBuilder b = new MeshBuilder(4096, 12288);
        int rim = colourArgb;
        int tyre = 0xFF17181A;
        int tyreSide = 0xFF1F2124;
        int dark = 0xFF0C0D0E;
        int steel = 0xFF9BA1A6;

        float outerR = 0.31f;                    // ~120/70-17 and 180/55-17
        float halfTyre = front ? 0.062f : 0.092f;
        float rimR = 0.215f;                     // 17 inch rim
        float halfRim = front ? 0.045f : 0.070f;
        int seg = 76;

        // ---- tyre: revolved crown profile, bead to bead over the tread.
        int prof = 25;
        float[][] tyreProfile = new float[prof][2];
        for (int i = 0; i < prof; i++) {
            float s = -1f + 2f * i / (prof - 1);          // -1 left, +1 right
            float x = s * halfTyre;
            float drop = (front ? 0.075f : 0.068f)
                    * (float) Math.pow(Math.abs(s), 2.6);
            float r = outerR - drop;
            if (i == 0 || i == prof - 1) r = rimR + 0.012f; // bead seat
            tyreProfile[i][0] = x;
            tyreProfile[i][1] = r;
        }
        b.setMaterial(BikeFactory.MATERIAL_TYRE);
        b.latheX(tyreProfile, 0f, 0f, tyre, seg, false);

        // Sidewall rings (slightly lighter, catches the light like lettering).
        for (int side = -1; side <= 1; side += 2) {
            float x = side * (halfTyre - 0.004f);
            // Profile order flips per side so the normal faces outward.
            float[][] ring = side < 0
                    ? new float[][]{{x, rimR + 0.018f},
                            {x - 0.003f, rimR + 0.030f},
                            {x - 0.002f, rimR + 0.042f}}
                    : new float[][]{{x + 0.002f, rimR + 0.042f},
                            {x + 0.003f, rimR + 0.030f},
                            {x, rimR + 0.018f}};
            b.latheX(ring, 0f, 0f, tyreSide, seg, false);
        }

        // ---- tyres: dry = slick (smooth crown, subtle wear sheen band,
        // no tread blocks); wet = recessed rain grooves/sipes only.
        if (wet) {
            int grooves = 44;
            for (int i = 0; i < grooves; i++) {
                float a = (float) Math.toRadians(i * 360f / grooves);
                for (int side = -1; side <= 1; side += 2) {
                    float x = side * halfTyre * 0.46f;
                    float r = outerR - 0.006f;
                    float aSide = a + side * 0.10f;
                    float py = r * (float) Math.cos(aSide);
                    float pz = r * (float) Math.sin(aSide);
                    b.boxRot(x, py, pz, halfTyre * 0.80f, 0.007f, 0.011f,
                            0f, (float) Math.toDegrees(aSide), side * 22f, dark);
                    // shoulder sipe
                    float xs = side * halfTyre * 0.80f;
                    float rs = outerR - 0.028f;
                    b.boxRot(xs, rs * (float) Math.cos(a), rs * (float) Math.sin(a),
                            halfTyre * 0.30f, 0.006f, 0.010f,
                            0f, (float) Math.toDegrees(a), side * 26f, dark);
                }
                // centre groove segment
                float rc = outerR - 0.004f;
                b.boxRot(0f, rc * (float) Math.cos(a), rc * (float) Math.sin(a),
                        0.010f, 0.006f, 0.030f,
                        0f, (float) Math.toDegrees(a), 0f, dark);
            }
        } else {
            // Slick wear sheen: two subtle polished bands, no tread.
            for (int side = -1; side <= 1; side += 2) {
                float x0 = side * halfTyre * 0.18f, x1 = side * halfTyre * 0.62f;
                float[][] band = side < 0
                        ? new float[][]{{x1, outerR - 0.0075f}, {x0, outerR - 0.0012f}}
                        : new float[][]{{x0, outerR - 0.0012f}, {x1, outerR - 0.0075f}};
                b.latheX(band, 0f, 0f, 0xFF232629, seg, false);
            }
        }
        // Sidewall lettering blocks (original markings), both tyre types.
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 18; i++) {
                float a = (float) Math.toRadians(i * 20f + (side > 0 ? 7f : 0f));
                float r = rimR + 0.052f;
                float py = r * (float) Math.cos(a);
                float pz = r * (float) Math.sin(a);
                b.boxRot(side * (halfTyre - 0.001f), py, pz,
                        0.004f, 0.018f, 0.030f,
                        0f, (float) Math.toDegrees(a), 0f,
                        i % 5 == 0 ? 0xFF8A9096 : tyreSide);
            }
        }

        b.setMaterial(BikeFactory.MATERIAL_PAINT);
        // ---- rim: closed channel cross-section.
        float[][] rimProfile = new float[][]{
                {-halfRim, rimR - 0.030f},
                {-halfRim, rimR + 0.004f},
                {-halfRim + 0.010f, rimR + 0.008f},
                {-halfRim + 0.014f, rimR - 0.012f},
                {-halfRim * 0.45f, rimR - 0.034f},
                {halfRim * 0.45f, rimR - 0.034f},
                {halfRim - 0.014f, rimR - 0.012f},
                {halfRim - 0.010f, rimR + 0.008f},
                {halfRim, rimR + 0.004f},
                {halfRim, rimR - 0.030f}};
        b.latheX(rimProfile, 0f, 0f, rim, seg, true);

        // Rim pinstripes in a lightened wheel colour.
        int stripe = MeshBuilder.shade(rim, 1.7f);
        for (int side = -1; side <= 1; side += 2) {
            float x = side * (halfRim + 0.0015f);
            float[][] stripeProfile = side < 0
                    ? new float[][]{{x, rimR - 0.006f}, {x, rimR + 0.002f}}
                    : new float[][]{{x, rimR + 0.002f}, {x, rimR - 0.006f}};
            b.latheX(stripeProfile, 0f, 0f, stripe, seg, false);
        }

        // ---- five split (Y) spokes, MT-09 style.
        float hubR = front ? 0.045f : 0.055f;
        // Gen1/2 chunky cast spokes; Gen3/4 slim SpinForged split spokes.
        float spokeThick = (front ? 0.030f : 0.040f) * (gen >= 3 ? 0.68f : 1.0f);
        for (int i = 0; i < 5; i++) {
            float base = i * 72f + 18f;
            // Main arm from hub.
            spoke(b, base, hubR * 0.6f, rimR - 0.075f, spokeThick, gen >= 3 ? 0.036f : 0.052f, rim);
            // Two branches to the rim.
            spoke(b, base - 13f, rimR - 0.105f, rimR - 0.018f,
                    spokeThick * 0.85f, 0.034f, rim);
            spoke(b, base + 13f, rimR - 0.105f, rimR - 0.018f,
                    spokeThick * 0.85f, 0.034f, rim);
        }

        // ---- hub, axle bore and (rear) cush-drive bulge.
        float hubHalf = front ? 0.052f : 0.068f;
        b.cylinderBetween(-hubHalf, 0f, 0f, hubHalf, 0f, 0f,
                hubR, hubR, rim, 36, true);
        b.cylinderBetween(-hubHalf - 0.004f, 0f, 0f, hubHalf + 0.004f, 0f, 0f,
                0.016f, 0.016f, steel, 16, true);
        if (!front) {
            // Sprocket carrier / cush drive on the left (-X, chain side).
            b.cylinderBetween(-0.095f, 0f, 0f, -0.062f, 0f, 0f,
                    0.085f, 0.078f, MeshBuilder.shade(rim, 0.8f), 28, true);
            for (int i = 0; i < 6; i++) {
                float a = (float) Math.toRadians(i * 60f);
                float py = 0.058f * (float) Math.cos(a);
                float pz = 0.058f * (float) Math.sin(a);
                b.cylinderBetween(-0.100f, py, pz, -0.090f, py, pz,
                        0.009f, 0.009f, steel, 10, true);
            }
        } else {
            // Disc carrier bosses both sides (discs themselves are in the bike).
            for (int side = -1; side <= 1; side += 2) {
                b.cylinderBetween(side * 0.048f, 0f, 0f, side * 0.062f, 0f, 0f,
                        0.058f, 0.058f, MeshBuilder.shade(rim, 0.85f), 24, true);
            }
        }

        // Valve stem.
        float va = (float) Math.toRadians(35.0);
        b.cylinderBetween(0f, (rimR - 0.030f) * (float) Math.cos(va),
                (rimR - 0.030f) * (float) Math.sin(va),
                0f, (rimR + 0.006f) * (float) Math.cos(va),
                (rimR + 0.006f) * (float) Math.sin(va),
                0.006f, 0.005f, dark, 8, true);

        return b.build();
    }

    /** One spoke arm: oriented box from radius r0 to r1 at angle aDeg. */
    private static void spoke(MeshBuilder b, float aDeg, float r0, float r1,
                              float thickX, float widthTangential, int argb) {
        float a = (float) Math.toRadians(aDeg);
        float rm = (r0 + r1) * 0.5f;
        float py = rm * (float) Math.cos(a);
        float pz = rm * (float) Math.sin(a);
        // Local +Y (spoke length) pitched onto the radial direction.
        // Rounded casting, not a sharp box spoke.
        b.roundedBoxRot(0f, py, pz, thickX, (r1 - r0) + 0.020f,
                widthTangential, 0f, aDeg, 0f, argb, 12, 8, 0.45f);
    }
}
