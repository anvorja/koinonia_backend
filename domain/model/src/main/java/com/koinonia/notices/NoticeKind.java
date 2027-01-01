package com.koinonia.notices;

import java.util.Optional;

/**
 * What someone is told about. The words never say who or why: they may be read on a locked phone, or by whoever is
 * next to it.
 */
public enum NoticeKind {
    ACCOUNT_VERIFIED("Tu cuenta ya está verificada", "La iglesia confirmó tu cuenta. Ya puedes ver la comunidad."),
    ACCOUNT_ANSWERED("Respuesta a tu verificación", "La oficina respondió tu solicitud. Ábrela para leerla."),
    AUTHENTICATOR_REMOVED("Cambió la seguridad de tu cuenta",
            "Quitaron tu app de autenticación. Si no lo pediste, avisa a la iglesia."),
    DATA_CHANGED("Tus datos cambiaron", "La iglesia actualizó tu ficha. Ábrela y revisa que esté bien."),
    DATA_ANSWERED("Respuesta sobre tus datos", "La oficina respondió lo que pediste. Ábrelo para leerlo."),
    BACKUP_MADE("Se hizo un respaldo", "Se descargó una copia cifrada de todos los datos de Koinonía."),
    BACKUP_DEVICE_ADDED("Equipo nuevo para respaldos",
            "Se agregó un equipo para sacar copias de los datos. Si nadie lo esperaba, avisa."),
    BACKUP_REFUSED("Intentos de sacar una copia",
            "Varias veces no se pudo comprobar quién pedía una copia de los datos. Si nadie lo intentaba, avisa."),
    ERASURE_WAITING("Datos por borrar",
            "Hay datos que ya cumplieron su plazo. Revísalos en la web y decide."),
    VERIFICATION_WAITING("Verificación por responder", "Una persona espera que la oficina la verifique."),
    URGENT_REPORT("Denuncia urgente", "Hay una denuncia urgente por revisar."),
    CONTACT_ASKED("Solicitud de contacto", "Una persona quiere hablar contigo. Mira la solicitud y decide."),
    CONTACT_ANSWERED("Respuesta a tu solicitud", "Respondieron tu solicitud de contacto."),
    FAMILY_ASKED("Solicitud de familia", "Una persona te pide confirmar un parentesco. Confírmalo o recházalo."),
    HOME_INVITED("Invitación a un hogar", "Te invitaron a un hogar. Decide si quieres entrar."),
    VISIT_ASSIGNED("Visita asignada", "Una persona espera tu visita."),
    PRAYER_WAITING("Petición de oración", "Una petición espera que la leas."),
    PRAYER_ANSWERED("Novedad en tu petición", "Una petición tuya cambió de estado."),
    PRAYER_REMINDER("Tu lista de oración", "Tienes peticiones guardadas para orar esta semana."),
    GROUP_WAITING("Propuesta de grupo", "Una propuesta de grupo espera que la leas."),
    GROUP_HOST_ASKED("Un grupo en tu casa", "Te preguntan si quieres recibir un grupo en tu casa. Decide."),
    GROUP_JOIN_ASKED("Solicitud de ingreso", "Una persona quiere entrar a tu grupo. Decide."),
    GROUP_CHANGED("Novedad en un grupo", "Hay una novedad en un grupo tuyo o al que pediste entrar."),
    GROUP_NEAR("Un grupo cerca de ti", "Hay un grupo que te puede quedar cerca. Míralo y decide."),
    HOME_CALL("¿Te gustaría ofrecer tu hogar?", "La iglesia busca casas para reunirse. Solo si quieres y puedes."),
    HOME_OFFER_WAITING("Una casa por revisar", "Una persona ofrece su casa para reuniones. Revísala."),
    HOME_OFFER_ANSWERED("Respuesta sobre tu casa", "Un pastor revisó la casa que ofreciste. Ábrelo para leerlo."),
    EVENT_CHANGED("Cambio en un encuentro", "Cambió o se canceló un encuentro en el que te inscribiste."),
    SERVICE_OFFERED("Alguien quiere servir", "Una persona se ofreció para servir en tu ministerio. Decide."),
    SERVICE_LEFT("Un cupo para servir quedó libre", "Una persona dejó de servir en tu ministerio."),
    SERVICE_CHANGED("Novedad en un servicio", "Hay una novedad sobre tu servicio en la iglesia."),
    CLEARANCE_WAITING("Autorización por revisar", "Una persona se ofreció para una tarea delicada. Revísala."),
    WELCOME_WAITING("Alguien nuevo espera", "Una persona nueva quiere que la acompañen. Mira si puedes."),
    WELCOME_FOLLOW_UP("Acompañamiento pendiente", "Una persona nueva espera noticias tuyas."),
    WELCOME_WITHDRAWN("Acompañamiento terminado", "Una persona que acompañabas ya no lo necesita."),
    WELCOME_CHANGED("Novedad en tu bienvenida", "Hay una novedad sobre quien te acompaña en la iglesia."),
    CARE_WAITING("Acompañamiento en casa", "Hay un acompañamiento que espera algo de ti."),
    CARE_VISIT("Novedad en una visita", "Hay una novedad en una visita que vas a hacer. Mírala antes de salir."),
    CARE_CHANGED("Novedad en tu solicitud", "Hay una novedad en lo que pediste a la iglesia. Ábrela y decide."),
    CARE_INCIDENT("Algo por revisar pronto", "Hay un reporte que espera al equipo de protección."),
    TRIP_ASKED("Alguien necesita transporte", "Una persona pidió cupo en tu viaje. Decide."),
    TRIP_LEFT("Un cupo quedó libre", "Una persona ya no va en tu viaje."),
    TRIP_CHANGED("Novedad en un viaje", "Hay una novedad en un viaje a un encuentro. Míralo antes de salir."),
    SHARING_WAITING("Donaciones y préstamos", "Hay algo por atender en donaciones y préstamos."),
    SHARING_CHANGED("Novedad en donaciones y préstamos", "Hay una novedad en algo que das, pides o prestas."),
    LOAN_ASKED("Alguien pide algo prestado", "Una persona quiere algo que prestas. Decide."),
    MEDICINE_WAITING("Algo por revisar en la iglesia", "Hay una donación que espera tu revisión."),
    STORE_WAITING("Inventario de donaciones", "Hay algo por mirar en el inventario de donaciones."),
    EMERGENCY("Emergencia: aviso de la iglesia", "Ábrelo y cuéntanos si estás bien. Si hay peligro, llama al 123."),
    EMERGENCY_HELP("Alguien necesita ayuda", "Hay algo por atender en la emergencia."),
    EMERGENCY_TASK("Te necesitan para ayudar", "Mira si puedes ir. No salgas antes de leerlo."),
    EMERGENCY_CHANGED("Novedad en la emergencia", "Hay una novedad en la ayuda. Míralo antes de salir."),
    LEARNING_WAITING("Talleres y mentorías", "Hay una propuesta que espera la revisión de la oficina."),
    LEARNING_ANSWERED("Respuesta a tu propuesta", "La oficina respondió tu taller o tu mentoría."),
    WORKSHOP_CHANGED("Novedad en un taller", "Hay una novedad en un taller en el que te inscribiste."),
    MENTORING_ASKED("Alguien pide mentoría", "Una persona quiere que la acompañes. Decide."),
    MENTORING_CHANGED("Novedad en una mentoría", "Hay una novedad en una mentoría tuya."),
    MARKET_WAITING("Emprendimientos y empleos", "Hay un anuncio que espera la revisión de la oficina."),
    MARKET_ANSWERED("Respuesta a tu anuncio", "La oficina respondió tu emprendimiento o tu empleo."),
    BUSINESS_ENDING("Confirma tu emprendimiento", "Dinos si sigue vigente. Si no, deja de mostrarse."),
    JOB_APPLIED("Nueva postulación", "Una persona se postuló a tu empleo."),
    JOB_CHANGED("Novedad en tu postulación", "Hay una novedad en un empleo al que te postulaste."),
    ASSISTANT_WAITING("Una pregunta espera respuesta", "Alguien quiere que una persona de la iglesia le responda."),
    ASSISTANT_ANSWERED("Respuesta a tu pregunta", "Una persona de la iglesia respondió lo que preguntaste.");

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

    /** Empty for what always reaches the phone: without it someone would be in danger, or would go for nothing. */
    public Optional<NoticeTopic> topic() {
        return Optional.ofNullable(switch (this) {
            case ACCOUNT_VERIFIED, ACCOUNT_ANSWERED, AUTHENTICATOR_REMOVED, ERASURE_WAITING,
                 BACKUP_MADE, BACKUP_DEVICE_ADDED, BACKUP_REFUSED,
                 DATA_CHANGED, DATA_ANSWERED, URGENT_REPORT,
                 VISIT_ASSIGNED, EVENT_CHANGED, TRIP_CHANGED, CARE_VISIT, CARE_CHANGED, CARE_INCIDENT, EMERGENCY,
                 EMERGENCY_HELP, EMERGENCY_TASK, EMERGENCY_CHANGED, WORKSHOP_CHANGED,
                 ASSISTANT_ANSWERED -> null;
            case CONTACT_ASKED, CONTACT_ANSWERED -> NoticeTopic.CONTACTS;
            case FAMILY_ASKED, HOME_INVITED -> NoticeTopic.FAMILY;
            case PRAYER_ANSWERED, PRAYER_REMINDER -> NoticeTopic.PRAYER;
            case GROUP_HOST_ASKED, GROUP_JOIN_ASKED, GROUP_CHANGED, GROUP_NEAR,
                 HOME_CALL, HOME_OFFER_ANSWERED -> NoticeTopic.GROUPS;
            case SERVICE_OFFERED, SERVICE_LEFT, SERVICE_CHANGED -> NoticeTopic.SERVICE;
            case WELCOME_FOLLOW_UP, WELCOME_WITHDRAWN, WELCOME_CHANGED -> NoticeTopic.WELCOME;
            case TRIP_ASKED, TRIP_LEFT -> NoticeTopic.TRIPS;
            case SHARING_CHANGED, LOAN_ASKED, MEDICINE_WAITING, STORE_WAITING -> NoticeTopic.SHARING;
            case MARKET_ANSWERED, BUSINESS_ENDING, JOB_APPLIED, JOB_CHANGED -> NoticeTopic.MARKET;
            case LEARNING_ANSWERED, MENTORING_ASKED, MENTORING_CHANGED -> NoticeTopic.LEARNING;
            case VERIFICATION_WAITING, PRAYER_WAITING, GROUP_WAITING, CLEARANCE_WAITING, WELCOME_WAITING,
                 CARE_WAITING, SHARING_WAITING, LEARNING_WAITING, MARKET_WAITING,
                 ASSISTANT_WAITING, HOME_OFFER_WAITING ->
                    NoticeTopic.OFFICE;
        });
    }
}
