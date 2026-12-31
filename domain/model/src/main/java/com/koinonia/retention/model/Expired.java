package com.koinonia.retention.model;

/** What is kept for some time. The database decides what is due: see V79. */
public enum Expired {
    REPORTS("Denuncias cerradas", "2 años; 10 años si hubo violencia o un menor en riesgo"),
    RECORDS("Datos de contacto de fichas inactivas",
            "5 años después de retirarse. Quedan el nombre y las fechas de membresía y bautismo"),
    DATA_REQUESTS("Solicitudes sobre los datos, ya respondidas", "2 años"),
    CONTACTS("Contactos por talentos, ya terminados", "1 año"),
    INVITATIONS("Invitaciones usadas, canceladas o vencidas", "90 días"),
    VISITS("Visitas hechas o canceladas", "2 años"),
    EVIDENCE("Constancia de quién hizo qué", "5 años");

    private final String title;
    private final String period;

    Expired(String title, String period) {
        this.title = title;
        this.period = period;
    }

    public String title() {
        return title;
    }

    public String period() {
        return period;
    }
}
