package com.edrift.mt09gp.game;

/** Fictional sponsor-style boards: invented brand names in our own
 *  logo-style typography (no real brands, no copied logo artwork). Pure data, headless-testable. */
public final class Sponsors {
    public static final class Board {
        public final String text, sub;
        public final int bg, fg, accent, style; // style 0 plain 1 stripe 2 border 3 split
        public Board(String text, String sub, int bg, int fg, int accent, int style) {
            this.text = text; this.sub = sub; this.bg = bg; this.fg = fg;
            this.accent = accent; this.style = style;
        }
    }

    public static final Board[] BOARDS = {
            new Board("VELOTYRE", "POWER SLICK", 0xFF0B1E4B, 0xFFFFFFFF, 0xFFF2A900, 1),
            new Board("TORQOIL", "RACING 300", 0xFFC8102E, 0xFFFFFFFF, 0xFF111111, 3),
            new Board("CHRONOVA", "OFFICIAL TIMEKEEPER", 0xFF111111, 0xFFFFFFFF, 0xFFC8102E, 2),
            new Board("SWIFTHAUL", "GLOBAL LOGISTICS", 0xFFF2A900, 0xFFC8102E, 0xFF111111, 0),
            new Board("LUBRIMAX", "MOTOR OILS", 0xFF0B3D91, 0xFFFFFFFF, 0xFFC8102E, 3),
            new Board("APEXGEAR", "RACING AHEAD", 0xFF111111, 0xFFFFFFFF, 0xFFF2A900, 1),
            new Board("HELMETIX", "HELMETS", 0xFFFFFFFF, 0xFF111111, 0xFFC8102E, 2),
            new Board("TITANFLOW", "EXHAUST SYSTEMS", 0xFF1A1A1A, 0xFFF2A900, 0xFFFFFFFF, 0),
            new Board("STOPFORCE", "BRAKING SYSTEMS", 0xFFC8102E, 0xFFFFFFFF, 0xFF111111, 1),
            new Board("SPARKLINE", "IGNITION", 0xFFFFFFFF, 0xFF0B3D91, 0xFFC8102E, 3),
            new Board("CHAINWORKS", "RACING CHAINS", 0xFF111111, 0xFFF2A900, 0xFFFFFFFF, 2),
            new Board("SOLARA", "ENERGY", 0xFFFF7A1A, 0xFFFFFFFF, 0xFF0B3D91, 1),
            new Board("NORTHPETROL", "ADVANCE FUEL", 0xFFF2A900, 0xFFC8102E, 0xFFFFFFFF, 0),
            new Board("VISORLINE", "EYEWEAR", 0xFF222222, 0xFFFFFFFF, 0xFF00A8C8, 2),
            new Board("NOVATECH", "TECHNOLOGY", 0xFFC8102E, 0xFFFFFFFF, 0xFF111111, 3),
            new Board("SKYWARD AIR", "FLY TO THE RACE", 0xFF5C0632, 0xFFFFFFFF, 0xFFF2A900, 1),
            new Board("CERVEZA SOL", "0,0", 0xFF0E7A5F, 0xFFFFFFFF, 0xFFF2A900, 0),
            new Board("ENDURA FUEL", "RACE BLEND", 0xFF0B7A3E, 0xFFFFFFFF, 0xFFC8102E, 2),
            new Board("SLICKOIL", "LUBRICANTS", 0xFFFFFFFF, 0xFFC8102E, 0xFF111111, 1),
            new Board("TIGERBREW", "CORPORATION", 0xFF0B1E4B, 0xFFF2A900, 0xFFFFFFFF, 3),
            new Board("VOLTDRINK", "UNLEASH IT", 0xFF0A0A0A, 0xFF8FE000, 0xFFFFFFFF, 0),
            new Board("PACESETTER", "OFFICIAL SAFETY CAR", 0xFF111111, 0xFFFFFFFF, 0xFF35B6C9, 2),
            new Board("DARK SIDE", "OF JAPAN", 0xFF0B1E4B, 0xFFFFFFFF, 0xFFC8102E, 1),
            new Board("CP3", "HYPER NAKED", 0xFF14181F, 0xFFFFFFFF, 0xFF19B8C9, 3),
    };

    private Sponsors() {}
}
