package com.edrift.mt09gp.bike;

/**
 * Procedural rider in a seated road-riding pose matched to the bike mesh:
 * hips on the seat (y ~0.90, z ~0.28), hands on the grips
 * (x +/-0.33, y 1.06, z -0.34), boots on the pegs (x +/-0.24, y 0.44, z 0.12).
 * Same coordinate system as the bike, so it can share the lean transform.
 */
final class RiderBuilder {

    private RiderBuilder() {
    }

    static MeshData build(int suitArgb, int helmetArgb) {
        return build(RiderOutfits.custom(suitArgb, helmetArgb), false);
    }

    static MeshData build(int suitArgb, int helmetArgb, boolean cockpit) {
        return build(RiderOutfits.custom(suitArgb, helmetArgb), cockpit);
    }

    static MeshData build(RiderOutfits.Outfit outfit, boolean cockpit) {
        MeshBuilder b = new MeshBuilder(12288, 36864);
        int suit = outfit.suit;
        int suitDark = outfit.secondary;
        int suitLight = outfit.accent;
        int black = 0xFF141518;
        int boot = outfit.boot;
        int glove = outfit.glove;
        int visor = outfit.visor;
        int white = 0xFFF2F2F0;
        int helmetArgb = outfit.helmet;

        int seg = 24;
        int rings = 16;

        // Materials: the racing suit (torso, arms, legs, gloves, boots)
        // is matte leather with no specular/env reflection; only the
        // helmet shell and visor keep a glossy reflection. Encoded per
        // vertex in UV.y for the renderer shader.
        b.setMaterial(BikeFactory.MATERIAL_MATTE_SUIT);

        // ---------------------------------------------------------- torso
        if (!cockpit) {
        // Pelvis and leaning torso (pitch < 0 tips the top forward, -Z).
        b.ellipsoid(0f, 0.92f, 0.27f, 0.165f, 0.135f, 0.155f,
                0f, -18f, 0f, suit, seg, rings);
        b.ellipsoid(0f, 1.08f, 0.10f, 0.195f, 0.270f, 0.155f,
                0f, -38f, 0f, suit, seg, rings);
        // Chest panel and centre zip.
        b.ellipsoid(0f, 1.10f, 0.015f, 0.150f, 0.220f, 0.120f,
                0f, -38f, 0f, suitDark, seg, rings);
        b.tube(new float[][]{{0f, 0.98f, 0.10f}, {0f, 1.10f, -0.015f},
                {0f, 1.24f, -0.115f}}, 0.008f, black, 8);
        // Aero back hump in the secondary panel colour, with an original
        // number-style plate and digit bars on its rear face.
        b.ellipsoid(0f, 1.20f, 0.17f, 0.110f, 0.150f, 0.110f,
                0f, -38f, 0f, suitDark, seg, rings);
        b.boxRot(0f, 1.205f, 0.272f, 0.135f, 0.150f, 0.014f,
                0f, -30f, 0f, suitLight);
        int digitTens = outfit.number / 10;
        int digitOnes = outfit.number % 10;
        for (int digit = 0; digit < 2; digit++) {
            int value = digit == 0 ? digitTens : digitOnes;
            float dx = digit == 0 ? -0.034f : 0.034f;
            // Seven-segment-inspired bars: enough to read as a race number
            // at game distance without copying any rider's number graphic.
            if (value != 1 && value != 4)
                b.boxRot(dx, 1.258f, 0.282f, 0.038f, 0.010f, 0.008f, 0f, -30f, 0f, black);
            if (value != 5 && value != 6)
                b.boxRot(dx + 0.021f, 1.232f, 0.284f, 0.009f, 0.042f, 0.008f, 0f, -30f, 0f, black);
            if (value != 2)
                b.boxRot(dx + 0.021f, 1.182f, 0.286f, 0.009f, 0.042f, 0.008f, 0f, -30f, 0f, black);
            if (value != 1 && value != 4 && value != 7)
                b.boxRot(dx, 1.156f, 0.288f, 0.038f, 0.010f, 0.008f, 0f, -30f, 0f, black);
            if (value == 0 || value == 2 || value == 6 || value == 8)
                b.boxRot(dx - 0.021f, 1.182f, 0.286f, 0.009f, 0.042f, 0.008f, 0f, -30f, 0f, black);
            if (value != 1 && value != 2 && value != 3 && value != 7)
                b.boxRot(dx - 0.021f, 1.232f, 0.284f, 0.009f, 0.042f, 0.008f, 0f, -30f, 0f, black);
            if (value != 0 && value != 1 && value != 7)
                b.boxRot(dx, 1.207f, 0.285f, 0.038f, 0.009f, 0.008f, 0f, -30f, 0f, black);
        }
        // Patterned chest graphics: each outfit gets a distinct graphic
        // language (diagonal, bands, centre stripe, chevrons, slash...).
        switch (outfit.pattern & 3) {
            case 0:
                b.tube(new float[][]{{-0.15f, 1.24f, -0.105f},
                        {0f, 1.13f, -0.125f}, {0.15f, 1.02f, -0.055f}},
                        0.020f, suitLight, 10);
                break;
            case 1:
                for (int i = 0; i < 3; i++)
                    b.tube(new float[][]{{-0.16f, 1.22f - i * 0.07f, -0.075f - i * 0.012f},
                            {0f, 1.20f - i * 0.07f, -0.125f - i * 0.010f},
                            {0.16f, 1.22f - i * 0.07f, -0.075f - i * 0.012f}},
                            0.014f, i == 1 ? white : suitLight, 10);
                break;
            case 2:
                b.tube(new float[][]{{0f, 1.30f, -0.125f},
                        {0f, 1.14f, -0.145f}, {0f, 0.99f, -0.055f}},
                        0.026f, suitLight, 10);
                break;
            default:
                for (int i = 0; i < 2; i++)
                    b.tube(new float[][]{{-0.15f, 1.25f - i * 0.11f, -0.085f},
                            {0f, 1.16f - i * 0.11f, -0.135f},
                            {0.15f, 1.25f - i * 0.11f, -0.085f}},
                            0.016f, suitLight, 10);
                break;
        }
        // Perforated chest panel dots and suit seams (high-detail read).
        for (int row = 0; row < 3; row++)
            for (int col = -2; col <= 2; col++)
                b.cylinderBetween(col * 0.045f, 1.06f + row * 0.045f, -0.128f,
                        col * 0.045f, 1.06f + row * 0.045f, -0.120f,
                        0.004f, 0.004f, black, 6, true);
        // Shoulder / chest accent stripes.
        for (int side = -1; side <= 1; side += 2) {
            b.tube(new float[][]{
                    {side * 0.07f, 1.26f, -0.10f},
                    {side * 0.15f, 1.18f, -0.045f},
                    {side * 0.18f, 1.04f, 0.05f}}, 0.016f, suitLight, 8);
            // Shoulder armour cap.
            b.ellipsoid(side * 0.205f, 1.215f, -0.055f,
                    0.075f, 0.070f, 0.080f, 0f, 0f, side * 12f,
                    suitDark, 18, 12);
            b.tube(new float[][]{
                    {side * 0.155f, 1.265f, -0.105f},
                    {side * 0.225f, 1.225f, -0.075f},
                    {side * 0.245f, 1.165f, -0.025f}}, 0.010f, suitLight, 8);
        }
        // Waist belt.
        b.tube(new float[][]{
                {-0.16f, 0.985f, 0.20f}, {-0.10f, 0.975f, 0.115f},
                {0f, 0.970f, 0.095f}, {0.10f, 0.975f, 0.115f},
                {0.16f, 0.985f, 0.20f}}, 0.020f, black, 8);

        } // end torso (hidden in cockpit)

        // ----------------------------------------------------------- arms
        for (int side = -1; side <= 1; side += 2) {
            float sx = side;
            // Upper arm: shoulder -> elbow (slightly out and down).
            b.tubeR(new float[][]{
                    {sx * 0.21f, 1.21f, -0.05f},
                    {sx * 0.28f, 1.10f, -0.10f},
                    {sx * 0.305f, 0.99f, -0.16f}},
                    new float[]{0.068f, 0.062f, 0.055f}, suit, 16, true);
            // Forearm: elbow -> wrist on the grip.
            b.tubeR(new float[][]{
                    {sx * 0.305f, 0.99f, -0.16f},
                    {sx * 0.325f, 1.015f, -0.26f},
                    {sx * 0.33f, 1.055f, -0.335f}},
                    new float[]{0.055f, 0.048f, 0.042f}, suit, 16, true);
            // Sleeve band in secondary/accent colours.
            b.tube(new float[][]{
                    {sx * 0.285f, 1.075f, -0.125f},
                    {sx * 0.305f, 1.015f, -0.155f}}, 0.061f, suitDark, 16);
            b.tube(new float[][]{
                    {sx * 0.300f, 1.040f, -0.145f},
                    {sx * 0.315f, 0.995f, -0.165f}}, 0.063f, suitLight, 16);
            // Elbow slider / armour.
            b.ellipsoid(sx * 0.315f, 0.985f, -0.145f,
                    0.045f, 0.055f, 0.055f, 0f, 0f, 0f, suitDark, 16, 12);
            // Forearm stripe.
            b.tube(new float[][]{
                    {sx * 0.345f, 1.00f, -0.18f},
                    {sx * 0.360f, 1.03f, -0.28f}}, 0.012f, suitLight, 8);
            // Glove wrapped on the grip + knuckle armour.
            b.ellipsoid(sx * 0.33f, 1.06f, -0.345f,
                    0.048f, 0.045f, 0.065f, 0f, 0f, 0f, glove, 18, 12);
            b.boxRot(sx * 0.33f, 1.10f, -0.36f, 0.070f, 0.022f, 0.060f,
                    0f, -12f, 0f, suitLight);
            // Glove cuff strap.
            b.tube(new float[][]{
                    {sx * 0.318f, 1.045f, -0.300f},
                    {sx * 0.345f, 1.060f, -0.320f}}, 0.046f, suitDark, 14);
            // Fingers curling under the grip.
            b.tube(new float[][]{
                    {sx * 0.295f, 1.045f, -0.385f},
                    {sx * 0.33f, 1.025f, -0.395f},
                    {sx * 0.365f, 1.045f, -0.385f}}, 0.016f, glove, 10);
        }

        // ----------------------------------------------------------- legs
        for (int side = -1; side <= 1; side += 2) {
            float sx = side;
            // Thigh: hip -> knee (knees gripping the tank cutouts).
            b.tubeR(new float[][]{
                    {sx * 0.125f, 0.89f, 0.25f},
                    {sx * 0.20f, 0.76f, 0.10f},
                    {sx * 0.235f, 0.635f, -0.015f}},
                    new float[]{0.095f, 0.088f, 0.072f}, suit, 18, true);
            // Shin: knee -> ankle above the peg.
            b.tubeR(new float[][]{
                    {sx * 0.235f, 0.635f, -0.015f},
                    {sx * 0.245f, 0.53f, 0.055f},
                    {sx * 0.24f, 0.455f, 0.115f}},
                    new float[]{0.068f, 0.058f, 0.048f}, suit, 16, true);
            // Knee armour + slider puck.
            b.ellipsoid(sx * 0.245f, 0.63f, -0.03f,
                    0.055f, 0.075f, 0.065f, 0f, 0f, 0f, suitDark, 18, 12);
            b.cylinderBetween(sx * 0.285f, 0.615f, -0.035f,
                    sx * 0.305f, 0.615f, -0.035f,
                    0.038f, 0.038f, suitLight, 16, true);
            // Outer thigh stripe.
            b.tube(new float[][]{
                    {sx * 0.20f, 0.88f, 0.24f},
                    {sx * 0.275f, 0.74f, 0.09f},
                    {sx * 0.29f, 0.64f, -0.01f}}, 0.015f, suitLight, 8);
            // Shin stripe continuing the suit graphic into the boot.
            b.tube(new float[][]{
                    {sx * 0.300f, 0.62f, -0.01f},
                    {sx * 0.305f, 0.52f, 0.055f},
                    {sx * 0.292f, 0.46f, 0.105f}}, 0.012f, suitLight, 8);
            // Boot: shin guard, foot on the peg, toe forward.
            b.boxRot(sx * 0.24f, 0.52f, 0.075f, 0.095f, 0.20f, 0.11f,
                    0f, 18f, 0f, boot);
            b.boxRot(sx * 0.24f, 0.445f, 0.055f, 0.090f, 0.075f, 0.27f,
                    0f, 4f, 0f, boot);
            b.ellipsoid(sx * 0.24f, 0.44f, -0.075f,
                    0.045f, 0.038f, 0.055f, 0f, 0f, 0f, boot, 16, 12);
            // Toe slider and sole.
            b.box(sx * 0.24f, 0.405f, 0.05f, 0.095f, 0.018f, 0.28f, black);
            b.boxRot(sx * 0.285f, 0.435f, -0.06f, 0.020f, 0.035f, 0.09f,
                    0f, 0f, 0f, suitLight);
            // Boot shin plate + heel accent in outfit colours.
            b.boxRot(sx * 0.24f, 0.555f, 0.018f, 0.082f, 0.13f, 0.018f,
                    0f, 18f, 0f, suitDark);
            b.boxRot(sx * 0.24f, 0.575f, 0.008f, 0.060f, 0.018f, 0.012f,
                    0f, 18f, 0f, suitLight);
        }

        // ---------------------------------------------------------- helmet
        if (!cockpit) {
        b.setMaterial(BikeFactory.MATERIAL_GLOSS_HELMET);
        float hx = 0f, hy = 1.40f, hz = -0.17f;
        // Neck / collar.
        b.cylinderBetween(0f, 1.24f, -0.10f, 0f, 1.33f, -0.145f,
                0.062f, 0.058f, black, 16, true);
        b.tube(new float[][]{
                {-0.10f, 1.27f, -0.06f}, {0f, 1.255f, -0.16f},
                {0.10f, 1.27f, -0.06f}}, 0.028f, suitDark, 10);
        // Shell.
        b.ellipsoid(hx, hy, hz, 0.128f, 0.140f, 0.155f,
                0f, -10f, 0f, helmetArgb, 28, 20);
        // Chin bar.
        b.ellipsoid(hx, hy - 0.085f, hz - 0.085f, 0.105f, 0.075f, 0.095f,
                0f, -10f, 0f, helmetArgb, 24, 16);
        // Visor: ellipsoid patch facing forward (-Z is theta -90).
        b.setMaterial(BikeFactory.MATERIAL_GLOSS_VISOR);
        b.ellipsoidPatch(hx, hy + 0.012f, hz, 0.132f, 0.144f, 0.159f,
                0f, -10f, 0f, visor, 52f, 98f, -148f, -32f, 24, 8);
        // Visor seal strip above the visor.
        b.setMaterial(BikeFactory.MATERIAL_GLOSS_HELMET);
        b.ellipsoidPatch(hx, hy + 0.012f, hz, 0.133f, 0.145f, 0.160f,
                0f, -10f, 0f, black, 46f, 54f, -140f, -40f, 20, 2);
        // Centre stripe over the crown, front to back.
        for (int i = 0; i < 7; i++) {
            float t = i / 6f;
            float a = (float) Math.toRadians(-70f + t * 150f);
            float py = hy + 0.143f * (float) Math.cos(a);
            float pz = hz + 0.158f * (float) Math.sin(a);
            b.boxRot(hx, py, pz, 0.055f, 0.010f, 0.075f,
                    0f, (float) Math.toDegrees(a), 0f,
                    outfit.helmetAccent);
        }
        // Crown and chin vents, rear spoiler, bottom trim.
        b.boxRot(hx, hy + 0.128f, hz - 0.055f, 0.070f, 0.025f, 0.09f,
                0f, -18f, 0f, black);
        b.boxRot(hx, hy - 0.105f, hz - 0.165f, 0.075f, 0.035f, 0.030f,
                0f, 10f, 0f, black);
        b.boxRot(hx, hy + 0.045f, hz + 0.160f, 0.150f, 0.018f, 0.055f,
                0f, 22f, 0f, outfit.helmetAccent);
        b.tube(new float[][]{
                {-0.115f, hy - 0.115f, hz + 0.02f},
                {-0.07f, hy - 0.13f, hz - 0.09f},
                {0f, hy - 0.135f, hz - 0.12f},
                {0.07f, hy - 0.13f, hz - 0.09f},
                {0.115f, hy - 0.115f, hz + 0.02f}}, 0.014f, black, 8);
        // Helmet side graphics + chin stripe in outfit colours.
        for (int side = -1; side <= 1; side += 2) {
            b.ellipsoidPatch(hx, hy, hz, 0.131f, 0.143f, 0.158f,
                    0f, -10f, 0f, outfit.helmetAccent,
                    72f, 112f, side < 0 ? 150f : -30f, side < 0 ? 205f : 25f,
                    12, 5);
            b.ellipsoidPatch(hx, hy, hz, 0.132f, 0.144f, 0.159f,
                    0f, -10f, 0f, suitLight,
                    104f, 118f, side < 0 ? 145f : -35f, side < 0 ? 210f : 30f,
                    12, 3);
        }
        b.boxRot(hx, hy - 0.128f, hz - 0.145f, 0.115f, 0.018f, 0.035f,
                0f, 10f, 0f, suitLight);
        // Side pods / visor pivots.
        for (int side = -1; side <= 1; side += 2) {
            b.cylinderBetween(side * 0.122f, hy + 0.01f, hz - 0.055f,
                    side * 0.136f, hy + 0.01f, hz - 0.055f,
                    0.026f, 0.026f, black, 14, true);
        }

        } // end helmet (hidden in cockpit)

        return b.build();
    }
}
