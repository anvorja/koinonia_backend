package com.koinonia.assistant.model;

/**
 * Always a text that the church approved, never one written by a machine.
 *
 * @param source where the church says it; {@code null} when there is none
 */
public record Answer(Kind kind, String text, String source) {
    public static final Answer DANGER = new Answer(Kind.DANGER, "Si tú u otra persona está en peligro, llama ya "
            + "al 123. Koinonía no atiende emergencias y este asistente no puede ayudarte con esto. Después busca a "
            + "alguien de confianza y a un pastor: en «Oración» puedes escribir algo que solo lean los pastores, y "
            + "en «Perfil», «Seguridad», puedes contar que alguien te hizo daño.", null);
    public static final Answer UNKNOWN = new Answer(Kind.UNKNOWN, "No encontré esto en la información de la iglesia, y "
            + "prefiero no inventar. Si quieres, tu pregunta la puede responder una persona.", null);
    public static final Answer LATER = new Answer(Kind.UNKNOWN, "Ahora mismo no puedo buscar más. El manual, en "
            + "«Perfil», explica paso a paso cómo usar Koinonía. Si quieres, tu pregunta la puede responder una "
            + "persona.", null);
    public static final Answer ADVICE = new Answer(Kind.ADVICE, "Eso es mejor conversarlo con una persona. Para que "
            + "lo lean solo los pastores, abre «Oración», «Tus peticiones», pulsa «Escribir una petición» y elige "
            + "«Los pastores». Si es algo de salud, consulta a un médico. Si hay peligro, llama al 123.", null);
    public static final Answer UNCLEAR = new Answer(Kind.UNCLEAR, "No entendí bien tu pregunta. Escríbela completa, "
            + "por ejemplo: «¿A qué hora es el culto?» o «¿Cómo pido oración?».", null);
    private static final String ONLY = "😊 Estoy aquí para ayudarte exclusivamente con información sobre nuestra "
            + "iglesia, sus horarios, ministerios, actividades y servicios. ¿En qué puedo ayudarte respecto a nuestra "
            + "comunidad?";
    public static final Answer OUTSIDE = new Answer(Kind.OUTSIDE, ONLY, null);

    public static Answer of(Passage passage) {
        return new Answer(Kind.ANSWERED, passage.text(),
                passage.source() == null ? null : passage.source() + ", «" + passage.title() + "»");
    }

    /** @param left refused questions before a pause */
    public static Answer warning(int left) {
        return new Answer(Kind.OUTSIDE, ONLY + (left == 1
                ? "\n\nSi vuelves a preguntar por otro tema, el asistente se pausará por un tiempo."
                : "\n\nSi haces varias preguntas de otros temas, el asistente se pausa por un tiempo."), null);
    }

    public enum Kind {
        ANSWERED,
        /** The church has not written it: a person may answer. */
        UNKNOWN,
        DANGER,
        /** A person helps with that. */
        ADVICE,
        UNCLEAR,
        /** Not about the church. It never says why. */
        OUTSIDE
    }
}
