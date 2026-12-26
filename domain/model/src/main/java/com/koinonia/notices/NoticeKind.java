package com.koinonia.notices;

/**
 * What someone is told about. The words never say who or why: they may be read on a locked phone, or by whoever is
 * next to it.
 */
public enum NoticeKind {
    URGENT_REPORT("Denuncia urgente", "Hay una denuncia urgente por revisar."),
    CONTACT_ASKED("Solicitud de contacto", "Una persona quiere hablar contigo. Mira la solicitud y decide."),
    CONTACT_ANSWERED("Respuesta a tu solicitud", "Respondieron tu solicitud de contacto."),
    FAMILY_ASKED("Solicitud de familia", "Una persona dice que es tu familiar. Confírmalo o recházalo."),
    HOME_INVITED("Invitación a un hogar", "Te invitaron a un hogar. Decide si quieres entrar."),
    VISIT_ASSIGNED("Visita asignada", "Una persona espera tu visita."),
    PRAYER_WAITING("Petición de oración", "Una petición espera que la leas."),
    PRAYER_ANSWERED("Novedad en tu petición", "Una petición tuya cambió de estado."),
    PRAYER_REMINDER("Tu lista de oración", "Tienes peticiones guardadas para orar esta semana.");

    private final String title;
    private final String text;

    NoticeKind(String title, String text) {
        this.title = title;
        this.text = text;
    }

    public String title() {
        return title;
    }

    public String text() {
        return text;
    }
}
