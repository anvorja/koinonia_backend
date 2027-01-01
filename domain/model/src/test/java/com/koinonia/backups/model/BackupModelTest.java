package com.koinonia.backups.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.shared.ErrorKind;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BackupModelTest {
    @Test
    void aDeviceHasAShortName() {
        assertThat(DeviceKey.name("  PC de la oficina ")).isEqualTo("PC de la oficina");
        assertThat(DeviceKey.name("x".repeat(40))).hasSize(40);
        for (final String wrong : new String[] {null, "  ", "x".repeat(41)}) {
            assertThatThrownBy(() -> DeviceKey.name(wrong)).isInstanceOf(BackupException.class);
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Mozilla/5.0 (Windows NT 10.0; Win64) Chrome/143.0.0.0 Safari/537.36 Edg/143.0 | Edge 143 | Windows",
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/143.0.0.0 Safari/537.36 | Chrome 143 | Linux",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Version/19.1 Safari/605.1.15 | Safari 19 | macOS",
        "Mozilla/5.0 (Linux; Android 16) Chrome/143.0.0.0 Mobile Safari/537.36 | Chrome 143 | Android",
        "Mozilla/5.0 (iPhone; CPU iPhone OS 19_0 like Mac OS X) CriOS/143.0 | Chrome 143 | iPhone",
        "curl | Desconocido | Desconocido"})
    void knowsTheBrowserAndTheSystem(String agent, String browser, String system) {
        assertThat(new Origin("10.0.0.1", agent)).returns(browser, Origin::browser).returns(system, Origin::system);
    }

    @Test
    void whatComesFromOutsideIsShortAndInOneLine() {
        assertThat(new Origin(null, null)).returns("", Origin::address).returns("", Origin::agent);
        assertThat(new Origin("1", "a\nb" + "x".repeat(900)).agent()).startsWith("a b").hasSize(400);
        assertThat(new BackupEvent.CopyFile("a\r\nb" + "x".repeat(200), 1, "d").name()).startsWith("a  b")
                .hasSize(120);
        assertThat(new BackupEvent.CopyFile(null, 1, "d").name()).isEmpty();
    }

    /** Whoever may use this section never reads that they may not: only what is missing. */
    @Test
    void everyRefusalSaysWhatToDo() {
        final List<BackupException> all = List.of(BackupException.codeNeeded(), BackupException.notProved(),
                BackupException.invalidDevice(), BackupException.tooManyDevices(), BackupException.notFound(),
                BackupException.notPermitted(), BackupException.tooSoon(),
                BackupException.onlyWeb(), BackupException.deviceWaiting(), BackupException.wrongNumber(),
                BackupException.requestEnded(), BackupException.locked(), BackupException.unavailable());
        assertThat(all).extracting(BackupException::getMessage).doesNotHaveDuplicates().allMatch(
                each -> each.endsWith("."));
        assertThat(all).extracting(BackupException::getKind).doesNotContain(ErrorKind.FORBIDDEN);
    }
}
