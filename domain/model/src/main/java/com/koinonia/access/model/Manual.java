package com.koinonia.access.model;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The user manual. It travels with the code, so each version explains exactly what that version does. In the file a
 * chapter is {@code # Title | ROLE, ROLE} (or {@code EVERYONE}), and each of its topics is {@code ## Title}.
 */
public record Manual(List<ManualChapter> chapters) {
    private static final String FILE = "/manual/manual.txt";
    private static final String EVERYONE = "EVERYONE";

    public Manual {
        chapters = List.copyOf(chapters);
    }

    public static Manual load() {
        try (InputStream file = Manual.class.getResourceAsStream(FILE)) {
            return parse(new String(file.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    static Manual parse(String text) {
        return new Manual(blocks(text, "# ").map(Manual::chapter).toList());
    }

    public List<ManualChapter> chaptersFor(Set<Role> roles) {
        return chapters.stream().filter(chapter -> chapter.isFor(roles)).toList();
    }

    private static ManualChapter chapter(String block) {
        final String[] parts = block.split("\n", 2);
        final String[] heading = parts[0].split(" \\| ");
        final Set<Role> readers = EVERYONE.equals(heading[1]) ? Set.of()
                : Arrays.stream(heading[1].split(", ")).map(Role::valueOf).collect(Collectors.toSet());
        return new ManualChapter(heading[0], readers, blocks(parts[1], "## ").map(Manual::topic).toList());
    }

    private static ManualChapter.Topic topic(String block) {
        final String[] parts = block.split("\n", 2);
        return new ManualChapter.Topic(parts[0], parts[1].strip());
    }

    private static Stream<String> blocks(String text, String mark) {
        return Arrays.stream(text.split("(?m)^" + mark)).filter(block -> !block.isBlank());
    }
}
