package com.koinonia.backups.model;

import java.util.List;

/**
 * From where someone did something: evidence of who, not a permission.
 *
 * @param address of the network they were in
 * @param agent   what their browser says about itself. It can lie, so it is kept as it came
 */
public record Origin(String address, String agent) {
    private static final int AGENT_MAX = 400;
    private static final String UNKNOWN = "Desconocido";
    /** In this order: each one also calls itself like the ones after it. */
    private static final List<Mark> BROWSERS = List.of(new Mark("Edg/", "Edge"), new Mark("EdgA/", "Edge"),
            new Mark("OPR/", "Opera"), new Mark("SamsungBrowser/", "Samsung Internet"),
            new Mark("Firefox/", "Firefox"), new Mark("FxiOS/", "Firefox"), new Mark("CriOS/", "Chrome"),
            new Mark("Chrome/", "Chrome"), new Mark("Version/", "Safari"), new Mark("Dart/", "App de Koinonía"));
    private static final List<Mark> SYSTEMS = List.of(new Mark("Windows", "Windows"), new Mark("Android", "Android"),
            new Mark("iPhone", "iPhone"), new Mark("iPad", "iPad"), new Mark("Mac OS X", "macOS"),
            new Mark("CrOS", "ChromeOS"), new Mark("Linux", "Linux"));

    public Origin {
        address = address == null ? "" : address;
        final String clean = agent == null ? "" : agent.replaceAll("\\p{Cntrl}", " ").strip();
        agent = clean.length() > AGENT_MAX ? clean.substring(0, AGENT_MAX) : clean;
    }

    /** With its main version, as «Chrome 143». */
    public String browser() {
        return BROWSERS.stream().filter(each -> agent.contains(each.text())).findFirst().map(each -> {
            final String rest = agent.substring(agent.indexOf(each.text()) + each.text().length());
            return (each.name() + " " + rest.replaceFirst("\\D.*", "")).strip();
        }).orElse(UNKNOWN);
    }

    public String system() {
        return SYSTEMS.stream().filter(each -> agent.contains(each.text())).findFirst().map(Mark::name)
                .orElse(UNKNOWN);
    }

    private record Mark(String text, String name) {
    }
}
