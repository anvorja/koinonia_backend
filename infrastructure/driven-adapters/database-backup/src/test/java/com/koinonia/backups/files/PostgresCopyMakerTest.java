package com.koinonia.backups.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.backups.model.BackupException;
import com.koinonia.backups.model.MadeCopy;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;
import javax.security.auth.x500.X500Principal;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cms.CMSAuthEnvelopedData;
import org.bouncycastle.cms.jcajce.JceKeyTransAuthEnvelopedRecipient;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** With a program in the place of pg_dump. */
class PostgresCopyMakerTest {
    private static final String SECRET = "clave-de-prueba";

    @TempDir
    private Path folder;
    private KeyPair key;
    private X509Certificate certificate;

    @BeforeEach
    void aKey() throws Exception {
        final KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        key = generator.generateKeyPair();
        final X500Principal name = new X500Principal("CN=Prueba");
        final Instant now = Instant.now();
        certificate = new JcaX509CertificateConverter().getCertificate(new JcaX509v3CertificateBuilder(name,
                java.math.BigInteger.ONE, Date.from(now), Date.from(now.plus(Duration.ofDays(1))), name,
                key.getPublic()).build(new JcaContentSignerBuilder("SHA256withRSA").build(key.getPrivate())));
    }

    @Test
    void whatItWritesOnlyOpensWithTheOtherHalfOfTheKey() throws Exception {
        final long before = waiting();
        final MadeCopy copy = maker("printf 'DATOS '; echo \"$PGPASSWORD $HOME $*\"", "").make();
        final byte[] file = read(copy);
        assertThat(new String(file, StandardCharsets.ISO_8859_1)).doesNotContain("DATOS").doesNotContain(SECRET);
        assertThat(copy.size()).isEqualTo(file.length);
        assertThat(copy.digest()).isEqualTo(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(file)));
        final String opened = new String(new CMSAuthEnvelopedData(file).getRecipientInfos().getRecipients().iterator()
                .next().getContent(new JceKeyTransAuthEnvelopedRecipient(key.getPrivate())
                        .setProvider(new BouncyCastleProvider())), StandardCharsets.UTF_8);
        // The variables of the application do not reach it.
        assertThat(opened).startsWith("DATOS " + SECRET + "  --format=custom").contains("--host=base ", "--port=5432 ",
                "--username=koinonia ", "--dbname=iglesia ", "--exclude-table-data=access.web_session*");
        assertThat(waiting()).isEqualTo(before + 1);
        copy.close();
        assertThat(waiting()).isEqualTo(before);
    }

    @Test
    void anIncompleteCopyIsNotACopy() throws Exception {
        final long before = waiting();
        for (final String program : List.of("echo DATOS; echo sin permiso >&2; exit 1", "echo DATOS; exec sleep 9")) {
            assertThatThrownBy(() -> maker(program, "otra").make()).isInstanceOf(BackupException.class);
        }
        assertThat(waiting()).isEqualTo(before);
    }

    @Test
    void withoutTheProgramThereAreNoCopies() {
        final PostgresCopyMaker none = new PostgresCopyMaker(new BackupProperties(List.of("/no/existe/pg_dump"), null,
                null, null, null, Duration.ofSeconds(1)), URI.create("postgresql://base/iglesia"), "koinonia", SECRET,
                certificate);
        assertThat(none.isReady()).isFalse();
        assertThatThrownBy(none::make).isInstanceOf(BackupException.class);
    }

    @Test
    void theKeyOfTheChurchIsReadable() throws IOException {
        assertThat(EncryptedFile.certificate(getClass().getResourceAsStream("/backups/respaldos.crt")).getPublicKey()
                .getAlgorithm()).isEqualTo("RSA");
        assertThatThrownBy(() -> EncryptedFile.certificate(new java.io.ByteArrayInputStream(new byte[] {1})))
                .isInstanceOf(IOException.class);
    }

    private PostgresCopyMaker maker(String program, String host) throws IOException {
        final Path file = Files.createTempFile(folder, "pg_dump", "");
        Files.writeString(file, "#!/bin/sh\n" + program + "\n");
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rwx------"));
        return new PostgresCopyMaker(new BackupProperties(List.of(file.toString()), host, null, null, null,
                Duration.ofSeconds(1)), URI.create("postgresql://base:5432/iglesia"), "koinonia", SECRET, certificate);
    }

    private static byte[] read(MadeCopy copy) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        copy.writeTo(out);
        return out.toByteArray();
    }

    private static long waiting() throws IOException {
        try (Stream<Path> files = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
            return files.filter(each -> each.getFileName().toString().matches("respaldo.*\\.p7m")).count();
        }
    }
}
