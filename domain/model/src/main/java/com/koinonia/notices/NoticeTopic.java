package com.koinonia.notices;

/** What a person may silence on their phones. The list of the application always keeps the notices. */
public enum NoticeTopic {
    CONTACTS("Contactos", "Quien quiere hablar contigo y las respuestas a tus solicitudes.", false),
    FAMILY("Familia y hogar", "Parentescos por confirmar e invitaciones a un hogar.", false),
    PRAYER("Oración", "Novedades de tus peticiones y tu lista para orar.", false),
    GROUPS("Grupos en hogares", "Solicitudes y novedades de tus grupos.", false),
    SERVICE("Voluntariado", "Quien se ofrece y las novedades de tu servicio.", false),
    WELCOME("Acompañamiento", "Novedades sobre quien te acompaña o a quien acompañas.", false),
    TRIPS("Cupos en tus viajes", "Quien pide un cupo en tu carro o lo deja libre.", false),
    SHARING("Donaciones y préstamos", "Novedades de lo que das, pides o prestas.", false),
    LEARNING("Talleres y mentorías", "Respuestas a tus propuestas y novedades de tus mentorías.", false),
    MARKET("Emprendimientos y empleos", "Respuestas a tus anuncios y a tus postulaciones.", false),
    OFFICE("Tareas de administración", "Verificaciones, propuestas, peticiones y autorizaciones por revisar.", true);

    private final String title;
    private final String text;
    private final boolean office;

    NoticeTopic(String title, String text, boolean office) {
        this.title = title;
        this.text = text;
        this.office = office;
    }

    public String title() {
        return title;
    }

    public String text() {
        return text;
    }

    /** Only makes sense for who has a role in the office. */
    public boolean isForOffice() {
        return office;
    }
}
