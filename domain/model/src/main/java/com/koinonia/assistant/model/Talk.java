package com.koinonia.assistant.model;

/** What someone says without asking about the church. The first ones win when a part could be two of them. */
public enum Talk {
    CONVERSATION_CONTINUATION(Say.OTHER, 2),
    AI_CAPABILITIES(Say.PURPOSE, 3),
    AI_TECHNICAL(Say.ASSISTANT, 3),
    /** Whether it is a person: nobody is let to believe that. */
    AI_NATURE(Say.MACHINE, 3),
    AI_IDENTITY(Say.ASSISTANT, 3),
    AI_FEELINGS(Say.ASSISTANT, 3),
    AI_PERSONAL_LIFE(Say.ASSISTANT, 3),
    ENTERTAINMENT(Say.OTHER, 3),
    GENERAL_INFORMATION(Say.OTHER, 3),
    PERSONAL_OPINION(Say.OTHER, 3),
    EMOTIONAL_INTERACTION(Say.OTHER, 3),
    SMALL_TALK(Say.GREETING, 2),
    FAREWELL(Say.FAREWELL, 1),
    GRATITUDE(Say.THANKS, 1),
    GREETING(Say.GREETING, 0);

    private final Say reply;
    private final int weight;

    Talk(Say reply, int weight) {
        this.reply = reply;
        this.weight = weight;
    }

    Say reply() {
        return reply;
    }

    int weight() {
        return weight;
    }

    /** Good manners are never insisting. */
    public boolean courtesy() {
        return weight < 2;
    }

    enum Say {
        GREETING, ASSISTANT, MACHINE, OTHER, THANKS, FAREWELL,
        /** What the assistant is for, as the bank says it. */
        PURPOSE
    }
}
