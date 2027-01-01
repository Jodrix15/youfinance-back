package com.example.finanzas.model.trofeo;

/**
 * @param codigo   no se cambia nunca: con él se guarda que el usuario ya lo tiene
 * @param objetivo cifra a la que hay que llegar; null = se consigue al hacerlo una vez
 * @param vivo     se mantiene mes a mes y puede quedar en pausa; si no, es para siempre
 */
public record Trofeo(String codigo, Integer objetivo, MetalEnum metal, boolean vivo) {
}
