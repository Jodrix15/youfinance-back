package com.example.finanzas.service;

import com.example.finanzas.dto.rango.RangoResponse;
import com.example.finanzas.dto.trofeo.AvisosVistosDTO;
import com.example.finanzas.dto.trofeo.TrofeosResponse;
import com.example.finanzas.model.UserEntity;

public interface TrofeoService {

    /** Todos los trofeos, con los recién conseguidos ya guardados. */
    TrofeosResponse getTrofeos(UserEntity user);

    /** Solo el rango, sin guardar nada. */
    RangoResponse getRango(UserEntity user);

    void marcarVistos(AvisosVistosDTO dto, UserEntity user);
}
