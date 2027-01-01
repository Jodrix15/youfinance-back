package com.example.finanzas.model.trofeo;

/**
 * Rangos del 1 al 10. Los puntos están probados con perfiles de ahorro del 5 % al 35 %: subir
 * cuesta cada vez más, y el último se alcanza sin deudas ni inversiones (4.150 puntos posibles).
 */
public enum RangoEnum {
    PLEBEYO("Plebeyo", 0),
    ESCUDERO("Escudero", 150),
    MERCADER("Mercader", 350),
    TERRATENIENTE("Terrateniente", 600),
    CABALLERO("Caballero", 900),
    BARON("Barón", 1250),
    CONDE("Conde", 1650),
    DUQUE("Duque", 2100),
    ARCHIDUQUE("Archiduque", 2650),
    EMPERADOR("Emperador", 3300);

    private static final int[] XP_DE_LOGROS = {0, 100, 250, 450, 700, 1000, 1400, 1900, 2500, 3200};

    private final String nombre;
    private final int xpMinimo;

    RangoEnum(String nombre, int xpMinimo) {
        this.nombre = nombre;
        this.xpMinimo = xpMinimo;
    }

    public String getNombre() {
        return nombre;
    }

    public int getXpMinimo() {
        return xpMinimo;
    }

    /** 1..10. */
    public int getNivel() {
        return ordinal() + 1;
    }

    public static RangoEnum deNivel(int nivel) {
        return values()[nivel - 1];
    }

    public static int nivelDeXp(int xp) {
        int nivel = 1;
        for (RangoEnum r : values()) {
            if (xp >= r.xpMinimo) {
                nivel = r.getNivel();
            }
        }
        return nivel;
    }

    /** Nivel que tenía un usuario con los logros antiguos, que daban 100 puntos cada uno. */
    public static int nivelDeLogros(int logros) {
        int nivel = 1;
        for (int i = 0; i < XP_DE_LOGROS.length; i++) {
            if (logros * 100 >= XP_DE_LOGROS[i]) {
                nivel = i + 1;
            }
        }
        return nivel;
    }
}
