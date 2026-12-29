package com.koinonia.sharing.model;

/** How something is counted. */
public enum Measure {
    UNIT("unidad", "unidades"),
    PACK("paquete", "paquetes"),
    BOX("caja", "cajas"),
    BOTTLE("botella", "botellas"),
    CAN("lata", "latas"),
    BAG("bolsa", "bolsas"),
    KILO("kilo", "kilos");

    private final String one;
    private final String many;

    Measure(String one, String many) {
        this.one = one;
        this.many = many;
    }

    String of(int quantity) {
        return quantity + " " + (quantity == 1 ? one : many);
    }
}
