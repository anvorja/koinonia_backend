package com.koinonia.market.model;

import java.util.stream.Stream;

/**
 * What an ad says. The place is a neighborhood, never the address of a home.
 *
 * @param paid     only a business: whether it is paid or voluntary
 * @param contact  only a business: how to reach them, if they want to write it
 * @param employer only a job, like {@code schedule}, {@code contract} and {@code pay}
 */
public record AdDetails(Kind kind, String title, String about, String neighborhood, Boolean paid, String contact,
                        String employer, String schedule, Contract contract, String pay) {
    private static final int TITLE_MIN = 5;
    private static final int TITLE_MAX = 100;
    private static final int ABOUT_MIN = 10;
    private static final int ABOUT_MAX = 1000;
    private static final int SHORT_MIN = 3;
    private static final int SHORT_MAX = 100;

    public static AdDetails business(String title, String about, String neighborhood, Boolean paid, String contact) {
        return new AdDetails(Kind.BUSINESS, title, about, neighborhood, paid, contact, null, null, null, null);
    }

    public static AdDetails job(String title, String about, String neighborhood, String employer, String schedule,
                                Contract contract, String pay) {
        return new AdDetails(Kind.JOB, title, about, neighborhood, null, null, employer, schedule, contract, pay);
    }

    AdDetails validate() {
        if (kind == null) {
            throw MarketException.invalid("Elige si es un emprendimiento o un empleo.");
        }
        final String cleanTitle = Texts.required(title, TITLE_MIN, TITLE_MAX, "Título");
        final String cleanAbout = Texts.required(about, ABOUT_MIN, ABOUT_MAX, "De qué se trata");
        final String cleanPlace = brief(neighborhood, "Barrio");
        if (kind == Kind.BUSINESS) {
            if (paid == null) {
                throw MarketException.invalid("Elige si es pagado o voluntario.");
            }
            requireNone(employer, schedule, contract, pay);
            return business(cleanTitle, cleanAbout, cleanPlace, paid,
                    Texts.optional(contact, SHORT_MIN, SHORT_MAX, "Cómo contactarte"));
        }
        if (contract == null) {
            throw MarketException.invalid("Elige el tipo de contrato.");
        }
        requireNone(paid, contact);
        return job(cleanTitle, cleanAbout, cleanPlace, brief(employer, "Quién contrata"), brief(schedule, "Horario"),
                contract, brief(pay, "Pago"));
    }

    private static String brief(String given, String name) {
        return Texts.required(given, SHORT_MIN, SHORT_MAX, name);
    }

    private static void requireNone(Object... others) {
        if (Stream.of(others).anyMatch(each -> each != null)) {
            throw MarketException.invalid("Revisa el anuncio: tiene datos que no corresponden.");
        }
    }

    public enum Kind {
        BUSINESS,
        JOB
    }
}
