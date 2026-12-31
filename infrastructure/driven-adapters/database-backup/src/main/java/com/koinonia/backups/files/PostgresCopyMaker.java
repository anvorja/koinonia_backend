package com.koinonia.backups.files;

import com.koinonia.backups.model.BackupException;
import com.koinonia.backups.model.MadeCopy;
import com.koinonia.backups.model.gateways.CopyMaker;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ProcessBuilder.Redirect;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** With pg_dump, the tool of PostgreSQL itself: what it writes, pg_restore puts back. */
class PostgresCopyMaker implements CopyMaker {
    private static final Logger LOG = LoggerFactory.getLogger(PostgresCopyMaker.class);
    private static final int DEFAULT_PORT = 5432;

    private final BackupProperties settings;
    private final List<String> command;
    private final String password;
    private final X509Certificate certificate;

    /** @param database address, as postgresql://host:port/name */
    PostgresCopyMaker(BackupProperties settings, URI database, String user, String password,
                      X509Certificate certificate) {
        this.settings = settings;
        this.password = password;
        this.certificate = certificate;
        final boolean elsewhere = settings.host() != null && !settings.host().isBlank();
        this.command = new ArrayList<>(settings.command());
        this.command.addAll(List.of("--format=custom", "--no-password",
                "--host=" + (elsewhere ? settings.host() : database.getHost()),
                "--port=" + (elsewhere || database.getPort() < 0 ? DEFAULT_PORT : database.getPort()),
                "--username=" + user, "--dbname=" + database.getPath().substring(1),
                // An open session would let someone in as another person.
                "--exclude-table-data=access.web_session*",
                "--exclude-table-data=backups.challenge", "--exclude-table-data=backups.permit"));
    }

    @Override
    public boolean isReady() {
        return !settings.command().isEmpty() && Files.isExecutable(Path.of(settings.command().getFirst()));
    }

    @Override
    public MadeCopy make() {
        if (!isReady()) {
            throw BackupException.unavailable();
        }
        try {
            return EncryptedFile.write(certificate, this::dump);
        } catch (IOException failed) {
            LOG.error("The copy of the database could not be made", failed);
            throw BackupException.unavailable();
        }
    }

    private void dump(OutputStream out) throws IOException {
        final ProcessBuilder builder = new ProcessBuilder(command).redirectError(Redirect.PIPE);
        // The rest of the variables of the application are secrets that it does not need.
        builder.environment().clear();
        builder.environment().put("PGPASSWORD", password);
        // The image brings its libraries next to it, apart from those of Java.
        builder.environment().put("LD_LIBRARY_PATH", Path.of(command.getFirst()).resolveSibling("../lib").normalize()
                .toString());
        final Process process = builder.start();
        final StringBuffer complaint = new StringBuffer();
        final Thread errors = Thread.ofVirtual().start(() -> read(process, complaint));
        // It also ends a pg_dump that stops writing, which would leave the copy waiting forever.
        final Thread limit = Thread.ofVirtual().start(() -> stopLate(process));
        try (InputStream in = process.getInputStream()) {
            in.transferTo(out);
            final int code = process.waitFor();
            errors.join();
            if (code != 0) {
                throw new IOException("pg_dump ended with " + code + ": " + complaint);
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new IOException(stopped);
        } finally {
            process.destroyForcibly();
            limit.interrupt();
        }
    }

    /** It names tables, never what they hold. */
    private static void read(Process process, StringBuffer complaint) {
        try (InputStream in = process.getErrorStream()) {
            complaint.append(new String(in.readNBytes(1000)).strip());
            in.transferTo(OutputStream.nullOutputStream());
        } catch (IOException closed) {
            LOG.debug("pg_dump closed its errors", closed);
        }
    }

    private void stopLate(Process process) {
        try {
            if (!process.waitFor(settings.longest().toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
            }
        } catch (InterruptedException finished) {
            Thread.currentThread().interrupt();
        }
    }
}
