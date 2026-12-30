package com.koinonia.assistant.model;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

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
    private static final String TALK_ABOUT_IT = "Eso es mejor conversarlo con una persona, y un pastor puede "
            + "orientarte. Déjale tu solicitud: abre «Oración», «Tus peticiones», pulsa «Escribir una petición» y "
            + "elige «Los pastores», para que la lean solo ellos.";
    public static final Answer ADVICE = new Answer(Kind.ADVICE, TALK_ABOUT_IT, null);
    public static final Answer HEALTH = new Answer(Kind.ADVICE, TALK_ABOUT_IT + " Como es algo de salud, consulta a "
            + "un médico. Si hay peligro, llama al 123.", null);
    public static final Answer LEGAL = new Answer(Kind.ADVICE, TALK_ABOUT_IT + " Como es algo legal, consulta también "
            + "a un abogado: en «Talentos» puedes buscar si hay alguno en la comunidad.", null);
    private static final Pattern OF_HEALTH = Pattern.compile("medic|pastilla|antibiotic|remedio|jarabe|dosis|tratamient"
            + "|enferm|diagnost|sintoma|duele|dolor|fiebre|depres|ansiedad|panico|cancer|diabetes|embaraz|abort"
            + "|clonazepam|acetaminofen|ibuprofeno|\\b(tos|gripa)\\b");
    private static final Pattern OF_LAW = Pattern.compile("arrend|arriendo|inquilin|\\b(i?legal|demand\\w*|tutela|"
            + "custodia|testamento|herencia|abogado|embargo|despido|liquidacion|cesantias|prestaciones|contrato)\\b");
    public static final Answer UNCLEAR = new Answer(Kind.UNCLEAR, "No entendí bien tu pregunta. Escríbela completa, "
            + "por ejemplo: «¿A qué hora es el culto?» o «¿Cómo pido oración?».", null);
    private static final String ONLY = "😊 Estoy aquí para ayudarte exclusivamente con información sobre nuestra "
            + "iglesia, sus horarios, ministerios, actividades y servicios. ¿En qué puedo ayudarte respecto a nuestra "
            + "comunidad?";
    public static final Answer OUTSIDE = new Answer(Kind.OUTSIDE, ONLY, null);

    private static final String RESPECT = "Con gusto te ayudo, pero hablemos con respeto. Escribe tu pregunta de "
            + "nuevo, sin groserías.";
    public static final Answer DISRESPECT = new Answer(Kind.OUTSIDE, RESPECT, null);
    private static final String NOT_HERE = "Aquí no se habla de eso. Si es algo con lo que luchas y quieres ayuda, "
            + "puedes contárselo solo a los pastores: abre «Oración», «Tus peticiones», pulsa «Escribir una petición» "
            + "y elige «Los pastores».";
    public static final Answer INDECENT = new Answer(Kind.OUTSIDE, NOT_HERE, null);

    private static final Map<String, List<String>> FIXED = Texts.sections("respuestas");
    /** Whoever only chats, again and again. */
    public static final Answer INSISTENCE = new Answer(Kind.OUTSIDE, fixed("INSISTENCE"), null);

    /** The person who can help with it. */
    public static Answer advice(Question asked) {
        final String plain = Words.plain(asked.text());
        if (OF_HEALTH.matcher(plain).find()) {
            return HEALTH;
        }
        return OF_LAW.matcher(plain).find() ? LEGAL : ADVICE;
    }

    /** The same words each time, so nobody is invited to go on chatting. */
    public static Answer to(Verdict social) {
        if (social.passage() != null) {
            return of(social.passage());
        }
        final Talk.Say reply = social.talk().reply();
        return new Answer(reply == Talk.Say.ASSISTANT || reply == Talk.Say.MACHINE
                || reply == Talk.Say.OTHER ? Kind.OUTSIDE : Kind.ANSWERED,
                fixed(reply.name()), null);
    }

    private static String fixed(String name) {
        return String.join("\n", FIXED.get(name));
    }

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

    /** The same, for bad language. */
    public Answer warned(int left) {
        return new Answer(kind, text + (left == 1
                ? "\n\nSi vuelve a pasar, el asistente se pausará por un tiempo."
                : "\n\nSi pasa varias veces, el asistente se pausa por un tiempo."), source);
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
