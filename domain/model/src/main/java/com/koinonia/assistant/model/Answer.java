package com.koinonia.assistant.model;

/** @param source where the church says it; {@code null} when there is none */
public record Answer(Kind kind, String text, String source) {
    public static final Answer DANGER = new Answer(Kind.DANGER, "Si tú u otra persona está en peligro, llama ya "
            + "al 123. Koinonía no atiende emergencias y este asistente no puede ayudarte con esto. Después busca a "
            + "alguien de confianza y a un pastor: en «Oración» puedes escribir algo que solo lean los pastores, y "
            + "en «Perfil», «Seguridad», puedes contar que alguien te hizo daño.", null);
    public static final Answer UNKNOWN = new Answer(Kind.UNKNOWN, "No encontré esto en la información de la iglesia, y "
            + "prefiero no inventar. Si quieres, tu pregunta la puede responder una persona.", null);

    public enum Kind {
        ANSWERED,
        /** The church has not written it: a person may answer. */
        UNKNOWN,
        DANGER
    }
}
