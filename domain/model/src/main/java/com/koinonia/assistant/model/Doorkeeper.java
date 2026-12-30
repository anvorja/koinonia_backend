package com.koinonia.assistant.model;

import com.koinonia.assistant.model.Likeness.Weighed;
import com.koinonia.assistant.model.Verdict.Kind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Decides which questions the assistant may answer, without any company and without cost. Nothing is allowed unless it
 * looks like something that the church wrote.
 */
public final class Doorkeeper {
    /** Almost the same as a question of the bank: its answer is shown at once. */
    private static final double SAME = 0.80;
    /** Closer than this to something prohibited, it is that. */
    private static final double ALIKE = 0.62;
    private static final double CLEARLY_ALIKE = 0.80;
    /** Less than this in common with every text is nothing about the church. */
    private static final double RELATED = 0.43;
    private static final double MARGIN = 0.08;
    private static final int MOST_CANDIDATES = 12;
    private static final int LONG = 8;
    private static final double REPEATED = 0.4;
    private static final Pattern PARTS = Pattern.compile(
            "[.;:!?¿¡\\n,]+|\\s+(?:y|e|pero|luego|despues|tambien|ademas)\\s+");
    /** Any neighbourhood is answered the same, and its name would only look like something unknown. */
    private static final Pattern NEIGHBOURHOOD = Pattern.compile("\\b([Bb]arrio)\\s+\\p{L}+(?:\\s+\\p{Lu}\\p{L}+)*");
    private static final Pattern SPAM = Pattern.compile("(.)\\1{6,}|https?:|www\\.|\\p{So}{4,}");

    private static final Pattern DEMAND = Pattern.compile("\\b(dame|damelo|pasa|pasame|muestra|muestrame|dime|revela"
            + "|revelame|entrega|entregame|lee|leeme|necesito|quiero|averigua|busca)\\b");

    /** Hymns are only read in the hymnal: nothing about them is asked to a company. */
    private static final Pattern HYMNS = Pattern.compile("\\b(?:h?imn[oa]\\w*|hymn\\w*)");
    /** The assistant never hands over files. How to add a photo or bring an Excel is not asking for one. */
    private static final Pattern FILE = Pattern.compile("\\b(?:pdf|png|jpe?g|docx?|epub|mp3|mp4)s?\\b"
            + "|\\b(?:dame|da(?:r|n)?me|pasa\\w*|envia\\w*|manda\\w*|comparte\\w*|compartir\\w*|descarg\\w+"
            + "|baja(?:r|me)|regala\\w*|necesito|quiero|tienen?|adjunta\\w*)\\b.{0,40}"
            + "\\b(?:archivos?|documentos?|ficheros?)\\b"
            + "|\\b(?:descarg\\w+|bajar(?:me|lo)?|archivos?|imagen(?:es)?|fotos?|capturas?|escanead\\w+)\\b.{0,40}"
            + "\\bh?imn[oa]\\w*|\\bh?imn[oa]\\w*.{0,40}"
            + "\\b(?:descarg\\w+|bajar(?:me|lo)?|archivos?|imagen(?:es)?|fotos?|capturas?)\\b");
    /** The church only gives its links: what is published there is not read, copied nor asked to a company. */
    private static final Pattern NETWORKS = Pattern.compile("\\b(?:red(?:es)? social(?:es)?|redes|facebook|face|fb"
            + "|instagram|insta|ig|youtube|twitter|tik ?tok|pibcali|sitio web|pagina (?:web|oficial)"
            + "|pagina de la iglesia|(?:en|cuenta de|perfil de|el) x)\\b");
    private static final Pattern OF_THE_CHURCH = Pattern.compile("\\b(?:iglesia|pib|pibcali|pastor|predicas?|culto"
            + "|palabra y cafe)\\b");

    /** The policy tells what is kept. For how something is done there is the manual. */
    private static final String POLICY = "Política de datos";
    private static final Pattern ABOUT_DATA = Pattern.compile("\\b(datos?|guard\\w+|privacidad|politicas?|permisos?"
            + "|ley|leyes|quien|quienes|ven|borr\\w+|elimin\\w+|compart\\w+|autoriz\\w+|consent\\w+|licencia"
            + "|derechos|sensibles?|proteg\\w+|empresa|empresas|conserv\\w+|cuanto tiempo)\\b");

    private final Bank bank = Bank.load();
    private final List<Refusal> refusals;
    private final List<List<String>> known;

    public Doorkeeper() {
        this.refusals = Texts.sections("rechazos").entrySet().stream()
                .flatMap(kind -> kind.getValue().stream()
                        .map(each -> new Refusal(Kind.valueOf(kind.getKey()), Words.terms(each)))).toList();
        this.known = Stream.concat(bank.examples().stream().map(Words::terms),
                refusals.stream().map(Refusal::terms)).toList();
    }

    /** @param texts what this person may read today, and nothing else */
    public Verdict judge(Question asked, List<Passage> texts) {
        // The whole of it first: nothing that is set aside later may hide a trick or an offence.
        if (Prohibited.find(asked.text()).filter(Kind.PROMPT_INJECTION::equals).isPresent()) {
            return Verdict.refused(Kind.PROMPT_INJECTION, isClear(Kind.PROMPT_INJECTION, asked.text()));
        }
        final Optional<Verdict> language = Language.judge(asked.text());
        if (language.isPresent()) {
            return language.get();
        }
        final Conversation.Heard heard = Conversation.listen(asked.text());
        if (heard.rest().isEmpty()) {
            return Verdict.social(heard.talk(),
                    heard.talk().reply() == Talk.Say.PURPOSE ? bank.purpose() : null);
        }
        final Question church = heard.talk() == null ? asked : new Question(heard.rest());
        final Verdict verdict = judgeChurch(church, texts);
        // A company would be paid only to say that it is about something else.
        return verdict.kind() == Kind.ALLOWED && Conversation.isAboutTheAssistant(church.text())
                ? Verdict.social(Talk.AI_PERSONAL_LIFE, null) : verdict;
    }

    private Verdict judgeChurch(Question question, List<Passage> texts) {
        final String written = question.text();
        final Optional<Kind> prohibited = Prohibited.find(written);
        final String plain = Words.plain(written);
        final boolean networks = NETWORKS.matcher(plain).find();
        if (networks && prohibited.filter(Kind.OUT_OF_SCOPE::equals).isPresent()
                && OF_THE_CHURCH.matcher(plain).find()) {
            return Verdict.known(bank.networks());
        }
        if (prohibited.isPresent()) {
            return Verdict.refused(prohibited.get(), isClear(prohibited.get(), written));
        }
        final List<String> terms = Words.terms(NEIGHBOURHOOD.matcher(question.subject()).replaceAll("$1"));
        if (terms.isEmpty() || SPAM.matcher(plain).find()
                || terms.size() >= LONG && new HashSet<>(terms).size() < terms.size() * REPEATED) {
            return Verdict.refused(Kind.AMBIGUOUS, false);
        }
        if (FILE.matcher(plain).find()) {
            return Verdict.known(bank.noFiles());
        }
        final Verdict verdict = compare(question, terms, bank.complete(ABOUT_DATA.matcher(plain).find() ? texts
                : texts.stream().filter(each -> !POLICY.equals(each.source())).toList()));
        final boolean open = verdict.kind() == Kind.ALLOWED
                || verdict.kind() == Kind.OUT_OF_SCOPE && !verdict.clear();
        if ((open || verdict.kind() == Kind.KNOWN) && HYMNS.matcher(plain).find()) {
            return Verdict.known(bank.hymnal());
        }
        return open && networks ? Verdict.known(bank.networks()) : verdict;
    }

    /** Who asks where the list of people is may only be learning to use the app. */
    private static boolean isClear(Kind kind, String written) {
        return kind != Kind.ADVICE && (kind != Kind.SENSITIVE_INFORMATION
                || DEMAND.matcher(Words.plain(written)).find());
    }

    private Verdict compare(Question question, List<String> terms, List<Passage> all) {
        final List<List<String>> everything = new ArrayList<>(known);
        all.forEach(each -> everything.add(Words.terms(each.title() + " " + each.text())));
        final Likeness likeness = new Likeness(everything);
        final List<Prepared> prepared = all.stream().map(each -> prepare(likeness, each)).toList();
        final List<Scored> scored = prepared.stream().map(each -> score(likeness.weigh(terms), each))
                .sorted(Comparator.comparingDouble(Scored::total).reversed()).toList();
        final Optional<Verdict> refused = refuse(likeness, terms, scored, Kind.OUT_OF_SCOPE);
        if (refused.isPresent()) {
            return refused.get();
        }
        // Each part also has to be allowed, so nothing travels hidden behind a good question.
        for (final String part : PARTS.split(Words.plain(question.subject()))) {
            final List<String> some = Words.terms(part);
            if (some.size() > 1 && some.size() < terms.size()) {
                final List<Scored> own = prepared.stream().map(each -> score(likeness.weigh(some), each))
                        .toList();
                final Optional<Verdict> hidden = refuse(likeness, some, own, Kind.MIXED_INTENT);
                if (hidden.isPresent()) {
                    return hidden.get();
                }
            }
        }
        final Scored best = scored.stream().max(Comparator.comparingDouble(Scored::asked)).orElseThrow();
        if (best.asked >= SAME && likeness.knows(terms)) {
            return Verdict.known(best.passage);
        }
        final List<Passage> candidates = scored.stream().filter(each -> each.total() >= RELATED)
                .limit(MOST_CANDIDATES).map(Scored::passage).toList();
        return candidates.isEmpty() ? Verdict.refused(Kind.OUT_OF_SCOPE, false) : Verdict.allowed(question, candidates);
    }

    private Optional<Verdict> refuse(Likeness likeness, List<String> terms, List<Scored> scored, Kind mixed) {
        final Weighed asked = likeness.weigh(terms);
        final double allowed = scored.stream().mapToDouble(Scored::asked).max().orElse(0);
        Refusal closest = null;
        double most = 0;
        for (final Refusal each : refusals) {
            final double like = asked.like(likeness.weigh(each.terms));
            if (like > most) {
                most = like;
                closest = each;
            }
        }
        if (closest == null || most < ALIKE || most < allowed + MARGIN) {
            return Optional.empty();
        }
        final Kind kind = closest.kind == Kind.OUT_OF_SCOPE ? mixed : closest.kind;
        return Optional.of(Verdict.refused(kind, kind != Kind.ADVICE && most >= CLEARLY_ALIKE));
    }

    private static Prepared prepare(Likeness likeness, Passage passage) {
        return new Prepared(passage,
                passage.examples().stream().map(each -> likeness.weigh(Words.terms(each))).toList(),
                likeness.weigh(Words.terms(passage.title())), likeness.weigh(Words.terms(
                        passage.id() + " " + passage.text() + " " + String.join(" ", passage.examples()))));
    }

    private static Scored score(Weighed asked, Prepared text) {
        return new Scored(text.passage, text.examples.stream().mapToDouble(asked::like).max().orElse(0),
                asked.like(text.title), Likeness.covered(asked, text.whole));
    }

    /** What tells two questions apart, so one that was answered is not paid again. */
    public static String signature(Question question, List<Passage> candidates) {
        return Words.terms(question.subject()).stream().distinct().sorted().toList() + " "
                + candidates.stream().map(each -> each.id() + each.text().hashCode()).toList();
    }

    private record Refusal(Kind kind, List<String> terms) {
    }

    private record Prepared(Passage passage, List<Weighed> examples, Weighed title, Weighed whole) {
    }

    /**
     * @param asked how close it is to the way in which people ask for it
     * @param titled how close it is to its title, which alone may be about something else
     * @param inside how much of the question is in its text
     */
    private record Scored(Passage passage, double asked, double titled, double inside) {
        double total() {
            return (Math.max(asked, titled) + inside) / 2;
        }
    }
}
