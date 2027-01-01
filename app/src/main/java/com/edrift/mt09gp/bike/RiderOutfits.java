package com.edrift.mt09gp.bike;

/**
 * Original selectable rider outfits. Colourways and graphic patterns are
 * inspired by the broad visual language of MotoGP leathers/helmets, but no
 * real rider, team, sponsor logo or likeness is copied.
 */
final class RiderOutfits {

    static final class Outfit {
        final String name;
        final int number;
        final int suit;
        final int secondary;
        final int accent;
        final int helmet;
        final int helmetAccent;
        final int visor;
        final int glove;
        final int boot;
        final int pattern;

        Outfit(String name, int number, int suit, int secondary, int accent,
               int helmet, int helmetAccent, int visor, int glove, int boot,
               int pattern) {
            this.name = name;
            this.number = number;
            this.suit = suit;
            this.secondary = secondary;
            this.accent = accent;
            this.helmet = helmet;
            this.helmetAccent = helmetAccent;
            this.visor = visor;
            this.glove = glove;
            this.boot = boot;
            this.pattern = pattern;
        }
    }

    private static final Outfit[] OUTFITS = {
            new Outfit("Midnight GP", 9,
                    0xFF102A6B, 0xFF0B0E16, 0xFF19D3E6,
                    0xFFF4F6F8, 0xFF102A6B, 0xFF174A7A,
                    0xFF102A6B, 0xFF111318, 0),
            new Outfit("Crimson Apex", 27,
                    0xFFB00020, 0xFF15161A, 0xFFF4F4F0,
                    0xFFB00020, 0xFF15161A, 0xFF151A20,
                    0xFF8F0018, 0xFF15161A, 1),
            new Outfit("Solar Factory", 41,
                    0xFFF2A900, 0xFF1434A4, 0xFF15161A,
                    0xFFF7C500, 0xFF1434A4, 0xFF8A5A00,
                    0xFF1434A4, 0xFF15161A, 2),
            new Outfit("Emerald GP", 63,
                    0xFF0E7A5F, 0xFF10201C, 0xFFC6E021,
                    0xFFF4F6F8, 0xFF0E7A5F, 0xFF0B4A3A,
                    0xFF0E7A5F, 0xFF10201C, 3),
            new Outfit("Violet Storm", 77,
                    0xFF5B2CB4, 0xFF140E24, 0xFFFF4FA3,
                    0xFF3B1D7A, 0xFFFF4FA3, 0xFF3A145E,
                    0xFF5B2CB4, 0xFF140E24, 4),
            new Outfit("Arctic Racer", 12,
                    0xFFF0F3F5, 0xFF174A7A, 0xFFD5001C,
                    0xFFF7F9FA, 0xFF174A7A, 0xFF174A7A,
                    0xFF174A7A, 0xFFF0F3F5, 5),
            new Outfit("Carbon Orange", 88,
                    0xFF24272B, 0xFF0C0D0F, 0xFFFF6A00,
                    0xFF17181A, 0xFFFF6A00, 0xFF7A3200,
                    0xFFFF6A00, 0xFF17181A, 6),
            new Outfit("Rose GP", 35,
                    0xFFC2185B, 0xFF180A14, 0xFF35E0C8,
                    0xFFFF4FA3, 0xFF180A14, 0xFF6E1040,
                    0xFFC2185B, 0xFF180A14, 7),
            new Outfit("Dark Side Black", 19,
                    0xFF0A0A0C, 0xFF050506, 0xFFD5001C,
                    0xFF0A0A0C, 0xFFD5001C, 0xFF101418,
                    0xFF0A0A0C, 0xFF0A0A0C, 8),
            new Outfit("Gold Champion", 1,
                    0xFFC99700, 0xFF151310, 0xFFF4F4F0,
                    0xFFFFC400, 0xFF151310, 0xFF2A1E00,
                    0xFFC99700, 0xFF151310, 9),
    };

    private RiderOutfits() {
    }

    static int count() {
        return OUTFITS.length;
    }

    static int clamp(int idx) {
        return idx < 0 ? 0 : (idx >= OUTFITS.length ? OUTFITS.length - 1 : idx);
    }

    static Outfit get(int idx) {
        return OUTFITS[clamp(idx)];
    }

    static Outfit custom(int suit, int helmet) {
        return new Outfit("Custom", 9, suit, MeshBuilder.shade(suit, 0.45f),
                0xFFF4F4F0, helmet, MeshBuilder.shade(helmet, 0.45f),
                0xFF10161C, MeshBuilder.shade(suit, 0.7f), 0xFF1B1C1F, 0);
    }
}
