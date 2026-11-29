package com.telemetry.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OperationalDrillTest {

    @Test
    @DisplayName("Caso normal: el ensayo operativo ejecuta carga, recuperación y seguridad")
    void casoNormal() {
        // TODO: implementar
    }

    @Test
    @DisplayName("Límite 1: el RTO del restore no excede el SLO declarado")
    void limiteRto() {
        // TODO: implementar
    }

    @Test
    @DisplayName("Límite 2: usuario no autorizado no puede escribir durante el ensayo")
    void limiteSeguridad() {
        // TODO: implementar
    }

    @Test
    @DisplayName("Fallo declarado: rollback falla sin fixture previo y se reporta sin corromper datos")
    void falloDeclaradoRollback() {
        // TODO: implementar
    }
}
