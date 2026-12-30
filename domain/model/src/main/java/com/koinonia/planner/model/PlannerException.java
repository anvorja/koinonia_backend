package com.koinonia.planner.model;

import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;

public final class PlannerException extends DomainException {
    private PlannerException(String code, ErrorKind kind, String message) {
        super(code, kind, message);
    }

    public static PlannerException invalid(String message) {
        return new PlannerException("INVALID_PLAN", ErrorKind.INVALID, message);
    }

    public static PlannerException changed() {
        return new PlannerException("PLAN_CHANGED", ErrorKind.CONFLICT,
                "Esto cambió mientras lo mirabas. Vuelve a buscar.");
    }

    public static PlannerException notFound() {
        return new PlannerException("NOT_FOUND", ErrorKind.NOT_FOUND, "No lo encontramos. Vuelve a buscar.");
    }

    public static PlannerException onlyPastors() {
        return new PlannerException("PASTORS_ONLY", ErrorKind.FORBIDDEN, "Eso lo decide un pastor.");
    }
}
