package dev.gimnasio.sistemagimnasio.application.readmodel;

/** Orden de la lista de socios. */
public enum MemberSort {
    /** Primero los cubiertos, del vencimiento más próximo; luego vencidos y bajas, del más reciente; al final, sin membresía. */
    VENCIMIENTO,
    /** Alfabético. */
    NOMBRE
}
