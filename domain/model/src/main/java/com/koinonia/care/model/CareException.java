package com.koinonia.care.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class CareException extends DomainException {

    private CareException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static CareException invalid(String message) {
        return new CareException("INVALID_CARE", ErrorKind.INVALID, message);
    }

    public static CareException notFound() {
        return new CareException("NOT_FOUND", ErrorKind.NOT_FOUND, "No lo encontramos. Actualiza la página.");
    }

    public static CareException changed() {
        return new CareException("CARE_CHANGED", ErrorKind.CONFLICT,
                "Esto cambió mientras lo mirabas. Actualiza la página.");
    }

    public static CareException consentNeeded() {
        return new CareException("CONSENT_NEEDED", ErrorKind.CONFLICT,
                "Para pedir acompañamiento, primero activa «Guardar mis datos» en Privacidad.");
    }

    public static CareException addressNeeded() {
        return new CareException("ADDRESS_NEEDED", ErrorKind.CONFLICT,
                "Falta la dirección. Escríbela en «Tus datos» o pídele a la oficina que la agregue a la ficha.");
    }

    public static CareException onlyAdults() {
        return new CareException("UNDERAGE", ErrorKind.CONFLICT,
                "El acompañamiento en casa es para mayores de edad. Si eres menor, habla con el adulto que te "
                        + "representa.");
    }

    public static CareException permissionNeeded() {
        return new CareException("PERMISSION_NEEDED", ErrorKind.INVALID,
                "Confirma que la persona te dio permiso para anotar esto.");
    }

    public static CareException alreadyOpen() {
        return new CareException("ALREADY_OPEN", ErrorKind.CONFLICT, "Esa persona ya tiene un acompañamiento abierto.");
    }

    public static CareException visitOpen() {
        return new CareException("VISIT_OPEN", ErrorKind.CONFLICT,
                "Ya hay una visita sin terminar. Ciérrala o cancélala antes de proponer otra.");
    }

    public static CareException talkFirst() {
        return new CareException("TALK_FIRST", ErrorKind.CONFLICT,
                "Primero habla con la persona sobre la visita anterior y márcalo aquí.");
    }

    public static CareException twoPeople() {
        return new CareException("TWO_PEOPLE", ErrorKind.INVALID, "La primera visita la hacen dos personas o más.");
    }

    /** The same answer for every reason: who asks must not learn of a block or a report. */
    public static CareException cannotGo() {
        return new CareException("CANNOT_GO", ErrorKind.CONFLICT,
                "Alguna de esas personas no puede ir en este caso. Elige a otra.");
    }

    public static CareException cannotLead() {
        return new CareException("CANNOT_LEAD", ErrorKind.CONFLICT,
                "Esa persona no puede ser responsable de este caso. Elige a otra.");
    }

    public static CareException personAnswers() {
        return new CareException("PERSON_ANSWERS", ErrorKind.CONFLICT,
                "Esta persona usa Koinonía: ella misma acepta la visita.");
    }

    public static CareException someoneElseAsks() {
        return new CareException("SOMEONE_ELSE_ASKS", ErrorKind.CONFLICT,
                "Como vas a esa visita, otra persona del equipo debe preguntarle si acepta.");
    }
}
