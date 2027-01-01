package com.example.finanzas.model.trofeo;

/** Dificultad de un trofeo y los puntos que da mientras cuenta. */
public enum MetalEnum {
    BRONCE(50), PLATA(100), ORO(200), PLATINO(400);

    private final int xp;

    MetalEnum(int xp) {
        this.xp = xp;
    }

    public int xp() {
        return xp;
    }
}
