package com.koinonia.backups.files;

import com.koinonia.backups.model.MadeCopy;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.Provider;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.MGF1ParameterSpec;
import java.util.HexFormat;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.cms.CMSAlgorithm;
import org.bouncycastle.cms.CMSAuthEnvelopedDataStreamGenerator;
import org.bouncycastle.cms.CMSException;
import org.bouncycastle.cms.jcajce.JceCMSContentEncryptorBuilder;
import org.bouncycastle.cms.jcajce.JceKeyTransRecipientInfoGenerator;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.OutputAEADEncryptor;
import org.bouncycastle.operator.jcajce.JcaAlgorithmParametersConverter;

/**
 * A message encrypted while it is written (CMS, AES-256-GCM), so what it holds never touches the disk in the clear.
 * Only the private half of the key opens it, and it is not in this server.
 */
final class EncryptedFile implements MadeCopy {
    private static final String SHA_256 = "SHA-256";
    /** Only for these messages: the rest of the application keeps the cryptography of the JDK. */
    private static final Provider CIPHERS = new BouncyCastleProvider();

    private final Path place;
    private final long size;
    private final String digest;

    private EncryptedFile(Path place, long size, String digest) {
        this.place = place;
        this.size = size;
        this.digest = digest;
    }

    static X509Certificate certificate(InputStream from) throws IOException {
        try (InputStream in = from) {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(in);
        } catch (GeneralSecurityException damaged) {
            throw new IOException(damaged);
        }
    }

    /** Nothing is left behind when it fails. */
    static EncryptedFile write(X509Certificate certificate, Writer content) throws IOException {
        final Path place = Files.createTempFile("respaldo", ".p7m");
        try {
            final MessageDigest digest = MessageDigest.getInstance(SHA_256);
            try (OutputStream file = new DigestOutputStream(Files.newOutputStream(place), digest);
                 OutputStream encrypted = encrypt(certificate, file)) {
                content.writeTo(encrypted);
            }
            return new EncryptedFile(place, Files.size(place), HexFormat.of().formatHex(digest.digest()));
        } catch (GeneralSecurityException | CMSException impossible) {
            Files.deleteIfExists(place);
            throw new IOException(impossible);
        } catch (IOException | RuntimeException failed) {
            Files.deleteIfExists(place);
            throw failed;
        }
    }

    private static OutputStream encrypt(X509Certificate certificate, OutputStream file)
            throws GeneralSecurityException, CMSException, IOException {
        final CMSAuthEnvelopedDataStreamGenerator message = new CMSAuthEnvelopedDataStreamGenerator();
        message.addRecipientInfoGenerator(new JceKeyTransRecipientInfoGenerator(certificate,
                new JcaAlgorithmParametersConverter().getAlgorithmIdentifier(PKCSObjectIdentifiers.id_RSAES_OAEP,
                        new OAEPParameterSpec(SHA_256, "MGF1", MGF1ParameterSpec.SHA256,
                                PSource.PSpecified.DEFAULT))).setProvider(CIPHERS));
        return message.open(file, (OutputAEADEncryptor)
                new JceCMSContentEncryptorBuilder(CMSAlgorithm.AES256_GCM).setProvider(CIPHERS).build());
    }

    @Override
    public long size() {
        return size;
    }

    @Override
    public String digest() {
        return digest;
    }

    @Override
    public void writeTo(OutputStream out) throws IOException {
        Files.copy(place, out);
    }

    @Override
    public void close() {
        try {
            Files.deleteIfExists(place);
        } catch (IOException failed) {
            throw new UncheckedIOException(failed);
        }
    }

    @FunctionalInterface
    interface Writer {
        void writeTo(OutputStream out) throws IOException;
    }
}
